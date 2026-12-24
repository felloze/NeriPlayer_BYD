package moe.ouom.neriplayer.ui.byd

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import moe.ouom.neriplayer.R as AppR
import moe.ouom.neriplayer.common.R as CoreCommonR
import moe.ouom.neriplayer.mod.page.ModBars
import moe.ouom.neriplayer.ui.haptic.HapticIconButton
import moe.ouom.neriplayer.ui.screen.mod.page.ModBarButtons

private val BydLibraryCompactTopBarHeight = 48.dp

/** 媒体库隐藏标题栏后的紧凑操作区：保留模组按钮与统计/最近播放入口。 */
@Composable
internal fun BydLibraryCompactTopActions(
    onOpenStats: () -> Unit,
    onOpenRecent: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(BydLibraryCompactTopBarHeight)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End
    ) {
        ModBarButtons(ModBars.LIBRARY)
        HapticIconButton(onClick = onOpenStats) {
            Icon(
                Icons.Filled.BarChart,
                contentDescription = stringResource(AppR.string.stats_title)
            )
        }
        HapticIconButton(onClick = onOpenRecent) {
            Icon(
                Icons.Outlined.History,
                contentDescription = stringResource(CoreCommonR.string.library_recent_played)
            )
        }
    }
}
