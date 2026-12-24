package moe.ouom.neriplayer.ui.byd

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import moe.ouom.neriplayer.ui.component.control.PullToRefreshBox
import moe.ouom.neriplayer.ui.screen.tab.home.HomeMods
import moe.ouom.neriplayer.ui.viewmodel.tab.HomeUiState

/** 首页是否正在刷新：隐藏标题栏后由下拉刷新承担，国际版看 YT Music 书架。 */
internal fun HomeUiState.bydHomeRefreshing(isInternational: Boolean, offlineMode: Boolean): Boolean =
    if (isInternational) {
        ytMusicHomeShelves.loading
    } else if (offlineMode) {
        false
    } else {
        playlistSections.any { it.section.loading } ||
            trendingSongSections.any { it.section.loading } ||
            radarSongSections.any { it.section.loading } ||
            radarPlaylists.loading ||
            biliMusicRank.loading ||
            biliMusicHot.loading
    }

/** 隐藏标题栏时禁用上游 HomeRefreshBox 的模组手势，避免与 BYD 下拉刷新叠成两层。 */
@Composable
internal fun rememberBydHomeRefreshMods(showTitleBar: Boolean, homeMods: HomeMods): HomeMods {
    val hiddenTitleBarMods = remember { HomeMods() }
    return if (showTitleBar) homeMods else hiddenTitleBarMods
}

/** 标题栏隐藏时由 BYD 下拉刷新接管首页内容，否则直接显示上游内容。 */
@Composable
internal fun BydHomeRefreshHost(
    showTitleBar: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    content: @Composable () -> Unit
) {
    BydHomeRefreshBox(
        enabled = !showTitleBar,
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        content = content
    )
}

/** 标题栏隐藏时用下拉刷新替代标题栏上的刷新按钮（BYD 车机模式）。 */
@Composable
internal fun BydHomeRefreshBox(
    enabled: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    content: @Composable () -> Unit
) {
    if (!enabled) {
        content()
        return
    }
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        content()
    }
}
