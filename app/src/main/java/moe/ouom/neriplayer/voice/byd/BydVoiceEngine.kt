package moe.ouom.neriplayer.voice.byd

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import moe.ouom.neriplayer.common.logging.NPLogger

internal object BydVoiceEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun dispatchBroadcast(context: Context, intent: Intent, onComplete: () -> Unit) {
        try {
            val appContext = context.applicationContext
            runCatching { BydVoiceRegistrar.ensureRegistered(appContext) }
            when (val action = intent.action.orEmpty()) {
                BydVoiceProtocol.ACTION_MEDIA_REGISTER -> onComplete()
                BydVoiceProtocol.ACTION_CONTROL -> {
                    val method = intent.getStringExtra(BydVoiceProtocol.EXTRA_CONTROL_METHOD).orEmpty()
                    val param = intent.getStringExtra(BydVoiceProtocol.EXTRA_CONTROL_PARAM).orEmpty()
                    enqueueBroadcast(appContext, BydVoiceKind.CONTROL, method, param, onComplete)
                }
                BydVoiceProtocol.ACTION_OPERATION -> {
                    val method = intent.getStringExtra(BydVoiceProtocol.EXTRA_OPERATION_METHOD).orEmpty()
                    val param = intent.getStringExtra(BydVoiceProtocol.EXTRA_OPERATION_PARAM).orEmpty()
                    enqueueBroadcast(appContext, BydVoiceKind.OPERATION, method, param, onComplete)
                }
                BydVoiceProtocol.ACTION_QUERY -> {
                    val method = intent.getStringExtra(BydVoiceProtocol.EXTRA_QUERY_METHOD).orEmpty()
                    val param = intent.getStringExtra(BydVoiceProtocol.EXTRA_QUERY_PARAM).orEmpty()
                    enqueueBroadcast(appContext, BydVoiceKind.QUERY, method, param, onComplete)
                }
                else -> {
                    NPLogger.d(BydVoiceProtocol.TAG, "ignore BYD broadcast action=$action")
                    onComplete()
                }
            }
        } catch (error: Throwable) {
            NPLogger.w(BydVoiceProtocol.TAG, "handle BYD broadcast failed", error)
            onComplete()
        }
    }

    fun dispatchBinder(
        context: Context,
        kind: BydVoiceKind,
        method: String,
        param: String,
        reply: (String) -> Unit
    ) {
        val appContext = context.applicationContext
        runCatching { BydVoiceRegistrar.ensureRegistered(appContext) }
        if (method.isBlank()) {
            reply(BydVoiceProtocol.resultJson("", BydVoiceProtocol.CODE_EXECUTION_FAILED, "empty method"))
            return
        }
        scope.launch {
            val result = execute(appContext, kind, method, param)
            reply(result)
        }
    }

    private fun enqueueBroadcast(
        appContext: Context,
        kind: BydVoiceKind,
        method: String,
        param: String,
        onComplete: () -> Unit
    ) {
        if (method.isBlank()) {
            NPLogger.w(BydVoiceProtocol.TAG, "drop BYD $kind request with empty method")
            onComplete()
            return
        }
        scope.launch {
            try {
                val result = execute(appContext, kind, method, param)
                BydVoiceProtocol.sendResultBroadcast(appContext, result)
            } finally {
                onComplete()
            }
        }
    }

    private suspend fun execute(
        context: Context,
        kind: BydVoiceKind,
        method: String,
        param: String
    ): String = try {
        BydVoiceController.handle(context, kind, method, param)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        NPLogger.w(BydVoiceProtocol.TAG, "BYD $kind/$method failed", error)
        BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_EXECUTION_FAILED, error.message)
    }
}
