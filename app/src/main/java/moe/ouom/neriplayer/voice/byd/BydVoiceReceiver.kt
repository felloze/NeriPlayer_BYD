package moe.ouom.neriplayer.voice.byd

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 汽水音乐 BYDMediaReceiverImpl 的等价入口：静态导出，接收车机语音广播。
 */
class BydVoiceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        BydVoiceEngine.dispatchBroadcast(context.applicationContext, intent) {
            runCatching { pendingResult.finish() }
        }
    }
}
