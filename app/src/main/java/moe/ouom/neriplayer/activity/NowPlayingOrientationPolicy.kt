package moe.ouom.neriplayer.activity

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import moe.ouom.neriplayer.util.platform.usesPhonePortraitLock

internal data class NowPlayingOrientationState(
    val playerOpen: Boolean = false,
    val portraitRequested: Boolean = false
) {
    fun onPlayerOpenChanged(open: Boolean): NowPlayingOrientationState = copy(
        playerOpen = open,
        portraitRequested = portraitRequested && playerOpen && open
    )

    fun returnToPortrait(): NowPlayingOrientationState = copy(portraitRequested = playerOpen)

    fun requestedOrientation(
        smallestScreenWidthDp: Int,
        uiMode: Int = Configuration.UI_MODE_TYPE_NORMAL
    ): Int = when {
        !usesPhonePortraitLock(smallestScreenWidthDp, uiMode) -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        playerOpen && !portraitRequested -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
}

/** 全屏编辑等页面临时指定屏幕方向；传 null 撤销，交回原有的方向策略 */
internal interface TemporaryOrientationHost {
    fun setTemporaryOrientation(orientation: Int?)
}

internal fun resolveActivityOrientation(policyOrientation: Int, temporaryOrientation: Int?): Int =
    temporaryOrientation ?: policyOrientation

internal fun shouldHideTabletNavigationBar(
    smallestScreenWidthDp: Int,
    isLandscape: Boolean,
    safeModeActive: Boolean,
    uiMode: Int = Configuration.UI_MODE_TYPE_NORMAL
): Boolean {
    // 横屏不再隐藏系统导航栏：避免与小白条显隐状态冲突；车机 Dock 也依赖导航栏保持可见
    return false
}
