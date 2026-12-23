package moe.ouom.neriplayer.ui.byd

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import moe.ouom.neriplayer.data.settings.generated.AutoSettingsKeys
import moe.ouom.neriplayer.data.settings.generated.AutoSettingsMetadata
import moe.ouom.neriplayer.ui.screen.tab.settings.cards.SettingsCardContext
import moe.ouom.neriplayer.ui.screen.tab.settings.miuix.MiuixSettingsSwitch
import moe.ouom.neriplayer.ui.screen.tab.settings.page.SettingsPage
import moe.ouom.neriplayer.ui.screen.tab.settings.page.miuixSettingsSectionCardItem
import moe.ouom.neriplayer.ui.settings.AutoSettingsListItem

/**
 * BYD fork 追加到设置页的卡片。
 *
 * 上游的 [moe.ouom.neriplayer.ui.screen.tab.settings.cards.settingsCards] 只在末尾保留一行
 * 调用，fork 的卡片全部收在这里，避免改动上游的 SettingsCard 枚举与页面清单。
 */
internal fun LazyListScope.bydSettingsCards(page: SettingsPage, context: SettingsCardContext) {
    if (page != SettingsPage.Theme) return
    miuixSettingsSectionCardItem(key = "${page.name}:title_bar") {
        BydSettingsTitleBarCard(
            checked = context.bindings.state.other.homeCards.showHomeTitleBar,
            onCheckedChange = context.bindings.homeActions::setHomeTitleBarVisible
        )
    }
}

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
