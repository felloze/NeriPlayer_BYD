package moe.ouom.neriplayer.ui.navigation

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * BYD 车机模式下的导航栏尺寸。
 *
 * 上游 [AppNavigationRail] 只保留调用点，所有数值与换算收在这个文件里，
 * 上游调整导航栏时不会与这里的改动抢同一段文本。
 */
internal val CarAppNavigationRailWidth = 120.dp
internal val AppNavigationRailItemSpacing = 8.dp
internal val CarAppNavigationRailItemSpacing = 24.dp
internal val AppNavigationRailIconSize = 24.dp
internal val CarAppNavigationRailIconSize = 28.dp

internal fun appNavigationRailWidth(isCar: Boolean): Dp =
    if (isCar) CarAppNavigationRailWidth else AppNavigationRailWidth

internal fun appNavigationRailItemSpacing(isCar: Boolean): Dp =
    if (isCar) CarAppNavigationRailItemSpacing else AppNavigationRailItemSpacing

internal fun appNavigationRailIconSize(isCar: Boolean): Dp =
    if (isCar) CarAppNavigationRailIconSize else AppNavigationRailIconSize

internal fun appNavigationRailLabelStyle(
    isCar: Boolean,
    clean: Boolean,
    typography: Typography
): TextStyle = when {
    isCar -> typography.labelLarge
    clean -> typography.labelSmall
    else -> typography.labelMedium
}
