package moe.ouom.neriplayer.ui.byd

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import moe.ouom.neriplayer.ui.component.control.IconButton
import moe.ouom.neriplayer.ui.screen.tab.settings.component.ThemeModeActionButton
import moe.ouom.neriplayer.ui.screen.tab.settings.component.settingsItemClickable
import moe.ouom.neriplayer.ui.screen.tab.settings.miuix.MiuixSettingsSwitch
import moe.ouom.neriplayer.ui.screen.tab.settings.page.settingsHighlightTarget
import moe.ouom.neriplayer.ui.settings.route.AppSettingsHostEnvironment
import moe.ouom.neriplayer.common.R as CoreCommonR

/** 设置页当前 BYD 标题栏配置，由 [BydSettingsHomeChromeProvider] 注入。 */
internal data class BydSettingsHomeChromeState(
    val showHomeTitleBar: Boolean = true,
    val compactTitle: (@Composable () -> Unit)? = null,
    val compactActions: (@Composable () -> Unit)? = null
)

internal val LocalBydSettingsHomeChrome = compositionLocalOf { BydSettingsHomeChromeState() }

@Composable
internal fun BydSettingsHomeChromeProvider(
    showTitleBar: Boolean,
    environment: AppSettingsHostEnvironment,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalBydSettingsHomeChrome provides BydSettingsHomeChromeState(
            showHomeTitleBar = showTitleBar,
            compactTitle = { BydSettingsCompactTitle() },
            compactActions = { BydSettingsThemeToggle(environment) }
        ),
        content = content
    )
}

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

/** 设置首页隐藏大标题栏后的固定顶栏。 */
@Composable
internal fun BydSettingsCompactHomeTopBar(
    title: (@Composable () -> Unit)?,
    actions: (@Composable () -> Unit)?,
    horizontalPadding: Dp
) {
    if (title == null && actions == null) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(48.dp)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (title != null) title()
        Spacer(Modifier.weight(1f))
        actions?.invoke()
    }
}

/** 设置详情页隐藏大标题栏后的紧凑顶栏。 */
@Composable
internal fun BydSettingsCompactDetailTopBar(
    title: String,
    onBack: () -> Unit,
    showBackButton: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(48.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showBackButton) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(CoreCommonR.string.action_back)
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = if (showBackButton) 4.dp else 16.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 个性化首页卡片里的「显示首页问候与日期」开关（BYD 专属设置项）。 */
@Composable
internal fun BydHomeGreetingRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val title = stringResource(CoreCommonR.string.settings_home_greeting_visible)
    ListItem(
        modifier = Modifier
            .settingsHighlightTarget("setting:home_greeting_visible")
            .settingsItemClickable { onCheckedChange(!checked) },
        leadingContent = {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        },
        headlineContent = {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingContent = {
            MiuixSettingsSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.semantics { contentDescription = title }
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}
