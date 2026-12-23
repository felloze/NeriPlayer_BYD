package moe.ouom.neriplayer.ui.byd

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
