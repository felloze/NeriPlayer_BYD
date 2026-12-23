package moe.ouom.neriplayer.ui.byd

import moe.ouom.neriplayer.data.settings.generated.AutoSettingInfo
import moe.ouom.neriplayer.ui.screen.tab.settings.page.SettingsPage
import moe.ouom.neriplayer.ui.screen.tab.settings.page.SettingsSearchScrollAnchor
import moe.ouom.neriplayer.ui.screen.tab.settings.page.cards

private val HomeHeaderDisplaySettingKeys = setOf(
    "home_greeting_visible",
    "home_title_bar_visible"
)

/**
 * 国际版模式下首页相关设置默认从搜索里隐藏，但首页问候语与标题栏开关是本分支新增的
 * 通用显示项，仍然需要能被搜到。
 */
internal fun bydKeepsHomeHeaderSetting(keyName: String): Boolean =
    keyName in HomeHeaderDisplaySettingKeys

/**
 * fork 新增设置项落在哪一页；未命中返回 null，交回上游按卡片归属推导。
 *
 * 上游按 `settingsCardOf(searchTargetId())?.page ?: settingsPageForSection(section)` 推导，
 * 而 fork 的卡片不在上游的 SettingsCard 枚举里，所以标题栏开关需要在这里显式指到主题页。
 */
internal fun bydSettingsPageFor(setting: AutoSettingInfo): SettingsPage? =
    when (setting.keyName) {
        "home_title_bar_visible" -> SettingsPage.Theme
        else -> null
    }

/**
 * fork 卡片不在上游的 SettingsCard 枚举里，搜索跳转的滚动位置按"页头 1 项 + 上游卡片数"
 * 补在 Theme 页最后；上游调整页头结构时只需改这里。
 */
internal fun bydSettingsSearchScrollAnchor(
    page: SettingsPage,
    targetId: String
): SettingsSearchScrollAnchor? {
    if (page != SettingsPage.Theme || targetId != "setting:home_title_bar_visible") return null
    return SettingsSearchScrollAnchor(itemIndex = 1 + page.cards.size)
}
