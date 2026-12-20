package moe.ouom.neriplayer.voice.byd

import android.content.Context
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import java.util.concurrent.atomic.AtomicReference
import moe.ouom.neriplayer.common.logging.NPLogger

/**
 * App 侧 IBydMediaListener 实现。BYD 服务注册时会传入该 Binder：
 * 1 = g(IBydMediaCallback)，2 = m(control)，3 = e(operation)，4 = a(query)。
 */
internal object BydVoiceListenerBinder : Binder() {
    private val appContextRef = AtomicReference<Context?>()
    private val remoteCallbackRef = AtomicReference<IBinder?>()

    fun attachContext(context: Context) {
        appContextRef.set(context.applicationContext)
    }

    fun clearRemoteCallback() {
        remoteCallbackRef.set(null)
    }

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        when (code) {
            1 -> {
                data.enforceInterface(BydVoiceProtocol.LISTENER_DESCRIPTOR)
                remoteCallbackRef.set(data.readStrongBinder())
                reply?.writeNoException()
                return true
            }
            2, 3, 4 -> {
                data.enforceInterface(BydVoiceProtocol.LISTENER_DESCRIPTOR)
                val method = data.readString().orEmpty()
                val param = data.readString().orEmpty()
                val kind = when (code) {
                    2 -> BydVoiceKind.CONTROL
                    3 -> BydVoiceKind.OPERATION
                    else -> BydVoiceKind.QUERY
                }
                val context = appContextRef.get()
                reply?.writeNoException()
                if (context != null) {
                    BydVoiceEngine.dispatchBinder(context, kind, method, param) { resultJson ->
                        deliverBinderResult(context, resultJson)
                    }
                } else {
                    NPLogger.w(BydVoiceProtocol.TAG, "listener call without context: kind=$kind method=$method")
                }
                return true
            }
        }
        return super.onTransact(code, data, reply, flags)
    }

    private fun deliverBinderResult(context: Context, resultJson: String) {
        val callback = remoteCallbackRef.get()
        val delivered = callback != null && BydVoiceProtocol.invokeRemoteCallback(
            binder = callback,
            mediaApp = context.packageName,
            resultJson = resultJson
        )
        if (!delivered) {
            BydVoiceProtocol.sendResultBroadcast(context, resultJson)
        }
    }
}
