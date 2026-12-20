package moe.ouom.neriplayer.voice.byd

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Parcel
import moe.ouom.neriplayer.common.logging.NPLogger

private val bydRegistrarLock = Any()
private var bydServiceConnection: BydServiceConnection? = null

/**
 * 复刻汽水音乐内置 SDK 的注册流程：绑定 com.byd.autovoice 的
 * AUTOVOICE_MEDIA_REGISTER 服务，再通过 IBydMediaAIDL.i 登记包名与媒体类型。
 */
internal object BydVoiceRegistrar {
    fun ensureRegistered(context: Context) {
        val appContext = context.applicationContext
        BydVoiceListenerBinder.attachContext(appContext)
        synchronized(bydRegistrarLock) {
            if (bydServiceConnection != null) return
            val conn = BydServiceConnection(appContext)
            val bound = runCatching {
                appContext.bindService(
                    Intent(BydVoiceProtocol.ACTION_MEDIA_REGISTER).setPackage(BydVoiceProtocol.BYD_PACKAGE),
                    conn,
                    Context.BIND_AUTO_CREATE
                )
            }.getOrDefault(false)
            if (bound) {
                bydServiceConnection = conn
            } else {
                NPLogger.d(BydVoiceProtocol.TAG, "BYD voice service not available or bind rejected")
            }
        }
    }
}

private class BydServiceConnection(private val context: Context) : ServiceConnection {
    override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
        if (service == null) return
        BydVoiceListenerBinder.attachContext(context)
        val packageName = context.packageName
        val mediaTypes = intArrayOf(BydVoiceProtocol.MEDIA_TYPE)
        // 与 SDK 的普通应用路径一致：userId==0 且无目标包时只调用
        // IBydMediaAIDL.i(packageName, mediaTypes, listener)（事务 1）
        val success = transact(service, 1) { data ->
            data.writeString(packageName)
            data.writeIntArray(mediaTypes)
            data.writeStrongBinder(BydVoiceListenerBinder)
        }
        NPLogger.i(
            BydVoiceProtocol.TAG,
            "BYD media registration sent: package=$packageName mediaType=${BydVoiceProtocol.MEDIA_TYPE} success=$success"
        )
    }

    override fun onServiceDisconnected(name: ComponentName?) {
        BydVoiceListenerBinder.clearRemoteCallback()
        synchronized(bydRegistrarLock) {
            if (bydServiceConnection === this) bydServiceConnection = null
        }
    }

    override fun onBindingDied(name: ComponentName?) {
        BydVoiceListenerBinder.clearRemoteCallback()
        synchronized(bydRegistrarLock) {
            if (bydServiceConnection === this) bydServiceConnection = null
        }
        runCatching { context.unbindService(this) }
        BydVoiceRegistrar.ensureRegistered(context)
    }

    private fun transact(service: IBinder, code: Int, writeArgs: (Parcel) -> Unit): Boolean {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(BydVoiceProtocol.AIDL_DESCRIPTOR)
            writeArgs(data)
            val ok = service.transact(code, data, reply, 0)
            if (ok) reply.readException()
            ok
        } catch (error: Throwable) {
            NPLogger.w(BydVoiceProtocol.TAG, "BYD AIDL transaction $code failed", error)
            false
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}
