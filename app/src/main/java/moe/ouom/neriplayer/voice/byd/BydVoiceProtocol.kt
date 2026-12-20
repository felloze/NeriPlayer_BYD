package moe.ouom.neriplayer.voice.byd

import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.Parcel
import org.json.JSONObject

internal enum class BydVoiceKind { CONTROL, OPERATION, QUERY }

internal object BydVoiceProtocol {
    const val TAG = "NERI-BydVoice"

    const val ACTION_CONTROL = "com.byd.action.AUTOVOICE_COMMON_CONTROL"
    const val ACTION_OPERATION = "com.byd.action.AUTOVOICE_COMMON_OPERATION"
    const val ACTION_QUERY = "com.byd.action.AUTOVOICE_COMMON_QUERY"
    const val ACTION_RESULT = "com.byd.action.AUTOVOICE_COMMON_RESULT"
    const val ACTION_MEDIA_REGISTER = "com.byd.action.AUTOVOICE_MEDIA_REGISTER"

    const val EXTRA_CONTROL_METHOD = "EXTRA_COMMON_CONTROL_METHOD"
    const val EXTRA_CONTROL_PARAM = "EXTRA_COMMON_CONTROL_PARAM"
    const val EXTRA_OPERATION_METHOD = "EXTRA_COMMON_OPERATION_METHOD"
    const val EXTRA_OPERATION_PARAM = "EXTRA_COMMON_OPERATION_PARAM"
    const val EXTRA_QUERY_METHOD = "EXTRA_COMMON_QUERY_METHOD"
    const val EXTRA_QUERY_PARAM = "EXTRA_COMMON_QUERY_PARAM"
    const val EXTRA_RESULT_MEDIA_APP = "mediaApp"
    const val EXTRA_RESULT = "result"

    const val BYD_PACKAGE = "com.byd.autovoice"
    const val AIDL_DESCRIPTOR = "com.bydsdk.autovoice.IBydMediaAIDL"
    const val LISTENER_DESCRIPTOR = "com.bydsdk.autovoice.IBydMediaListener"
    const val CALLBACK_DESCRIPTOR = "com.bydsdk.autovoice.IBydMediaCallback"

    const val MEDIA_TYPE = 1001
    const val MEDIA_SOURCE = 12

    const val CODE_SUCCESS = 0
    const val CODE_EXECUTION_FAILED = 1
    const val CODE_NOT_SUPPORTED = 3
    const val CODE_NO_DATA = 7
    const val CODE_NOT_LOGGED_IN = 5
    const val CODE_NETWORK_UNAVAILABLE = 6

    fun resultJson(method: String, code: Int, msg: Any? = null): String {
        val json = JSONObject()
        json.put("action", method)
        json.put("code", code)
        if (code == CODE_SUCCESS) {
            json.put("msg", msg ?: "")
        } else {
            json.put("msg", msg ?: reasonFor(code))
        }
        return json.toString()
    }

    fun reasonFor(code: Int): String = when (code) {
        CODE_SUCCESS -> "success"
        CODE_EXECUTION_FAILED -> "execution_failed"
        CODE_NOT_SUPPORTED -> "not_supported"
        CODE_NO_DATA -> "no_data"
        4 -> "user_agreement_required_or_not_authorized"
        CODE_NOT_LOGGED_IN -> "user_not_logged_in"
        CODE_NETWORK_UNAVAILABLE -> "network_unavailable"
        8 -> "vip_or_no_playback_permission"
        9 -> "purchase_required"
        18 -> "privacy_terms_not_agreed"
        else -> "unknown"
    }

    fun sendResultBroadcast(context: Context, resultJson: String) {
        val intent = Intent(ACTION_RESULT).apply {
            setPackage(BYD_PACKAGE)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            putExtra(EXTRA_RESULT_MEDIA_APP, context.packageName)
            putExtra(EXTRA_RESULT, resultJson)
        }
        runCatching { context.sendBroadcast(intent) }
    }

    fun invokeRemoteCallback(binder: IBinder, mediaApp: String, resultJson: String): Boolean {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(CALLBACK_DESCRIPTOR)
            data.writeString(mediaApp)
            data.writeString(resultJson)
            val ok = binder.transact(1, data, reply, 0)
            if (ok) reply.readException()
            ok
        } catch (_: Throwable) {
            false
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}
