package moe.ouom.neriplayer.ui.byd

import androidx.compose.runtime.Composable
import moe.ouom.neriplayer.data.settings.generated.AutoSettingsKeys
import moe.ouom.neriplayer.data.settings.generated.AutoSettingsMetadata
import moe.ouom.neriplayer.ui.byd.logs.BydVoiceLogEntryCard
import moe.ouom.neriplayer.ui.screen.tab.settings.cards.SettingsCardContent
import moe.ouom.neriplayer.ui.screen.tab.settings.miuix.MiuixSettingsSwitch
import moe.ouom.neriplayer.ui.screen.tab.settings.page.SettingsCard
import moe.ouom.neriplayer.ui.settings.AutoSettingsListItem

/**
 * BYD fork 的卡片内容。
 *
 * 上游 [SettingsCard] 枚举只多一行 `ThemeHomeTitleBar`，卡片内容与渲染都收在这里，
 * 由上游的 `SettingsCardContents` 合并进来，因此搜索、滚动定位、卡片顺序全部沿用上游机制。
 */
internal val BydSettingsCardContents: Map<SettingsCard, SettingsCardContent> = mapOf(
    SettingsCard.ThemeHomeTitleBar to { context ->
        BydSettingsTitleBarCard(
            checked = context.bindings.state.other.homeCards.showHomeTitleBar,
            onCheckedChange = context.bindings.homeActions::setHomeTitleBarVisible
        )
    },
    SettingsCard.BydVoiceLogs to { BydVoiceLogEntryCard() }
)

@Composable
internal fun BydSettingsTitleBarCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    AutoSettingsListItem(
        setting = AutoSettingsMetadata.requireSetting(AutoSettingsKeys.HOME_TITLE_BAR_VISIBLE),
        trailingContent = {
            MiuixSettingsSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        },
        onClick = { onCheckedChange(!checked) }
    )
}
