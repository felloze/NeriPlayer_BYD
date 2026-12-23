package moe.ouom.neriplayer.ui.byd

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import moe.ouom.neriplayer.common.R as CoreCommonR
import moe.ouom.neriplayer.ui.screen.tab.settings.component.ThemeModeActionButton
import moe.ouom.neriplayer.ui.settings.route.AppSettingsHostEnvironment

/** 隐藏标题栏后的紧凑标题（BYD 车机模式）。 */
@Composable
internal fun BydSettingsCompactTitle() {
    Text(
        text = stringResource(CoreCommonR.string.settings_title),
        style = MaterialTheme.typography.titleMedium
    )
}

/** 设置页标题栏上的深浅色切换按钮，标题栏隐藏时复用为紧凑操作区。 */
@Composable
internal fun BydSettingsThemeToggle(environment: AppSettingsHostEnvironment) {
    ThemeModeActionButton(
        isDarkTheme = environment.isDarkTheme,
        onToggleRequest = environment.onThemeToggleRequest
    )
}
