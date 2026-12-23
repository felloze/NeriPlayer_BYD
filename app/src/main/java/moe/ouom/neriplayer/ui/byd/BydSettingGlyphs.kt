package moe.ouom.neriplayer.ui.byd

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.ui.graphics.Color
import moe.ouom.neriplayer.ui.settings.SettingGlyph

private val BydOrange = Color(0xFFFF9F0A)
private val BydIndigo = Color(0xFF5E5CE6)

/**
 * BYD fork 专属设置项的图标。
 *
 * 上游 [moe.ouom.neriplayer.ui.settings.settingGlyphFor] 只保留一行回落调用，
 * fork 的条目全部收在这里，避免与上游的 when 块争夺同一段文本。
 */
internal fun bydSettingGlyphFor(key: String): SettingGlyph? = when (key) {
    "home_greeting_visible" -> SettingGlyph(Icons.Rounded.Schedule, BydOrange)
    "home_title_bar_visible" -> SettingGlyph(Icons.Rounded.ViewAgenda, BydIndigo)
    else -> null
}
