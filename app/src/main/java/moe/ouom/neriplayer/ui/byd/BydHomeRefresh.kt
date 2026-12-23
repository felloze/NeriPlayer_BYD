package moe.ouom.neriplayer.ui.byd

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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

/** 标题栏隐藏时用下拉刷新替代标题栏上的刷新按钮（BYD 车机模式）。 */
@OptIn(ExperimentalMaterial3Api::class)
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
