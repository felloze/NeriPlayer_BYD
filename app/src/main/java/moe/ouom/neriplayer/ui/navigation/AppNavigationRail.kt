package moe.ouom.neriplayer.ui.navigation

import android.content.res.Configuration
import moe.ouom.neriplayer.ui.component.navigation.cleanSelectedTabIcon
import moe.ouom.neriplayer.ui.theme.LocalHasCustomBackground
import moe.ouom.neriplayer.ui.theme.NeriDesign
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import moe.ouom.neriplayer.ui.BottomBarLayoutInsets
import moe.ouom.neriplayer.ui.banner.OfflineModeBottomBanner
import moe.ouom.neriplayer.ui.component.navigation.isNeriNavigationDestinationSelected
import moe.ouom.neriplayer.ui.component.navigation.resolveBottomBarFallbackScrimAlpha
import moe.ouom.neriplayer.ui.component.navigation.resolveBottomBarSelectionAlpha
import moe.ouom.neriplayer.ui.effect.glass.AdvancedGlassRole
import moe.ouom.neriplayer.ui.effect.glass.AdvancedGlassSurface
import moe.ouom.neriplayer.ui.effect.glass.LocalAdvancedGlassController
import moe.ouom.neriplayer.ui.haptic.performHapticFeedback
import moe.ouom.neriplayer.ui.resolveBottomBarLayoutInsets
import moe.ouom.neriplayer.util.platform.PHONE_SMALLEST_SCREEN_WIDTH_DP
import moe.ouom.neriplayer.util.platform.isCarUiMode

internal val AppNavigationRailWidth = 96.dp
internal val CarAppNavigationRailWidth = 120.dp
internal val AppNavigationRailItemSpacing = 8.dp
internal val CarAppNavigationRailItemSpacing = 24.dp
internal val AppNavigationRailIconSize = 24.dp
internal val CarAppNavigationRailIconSize = 28.dp
private val AppNavigationRailMinWindowWidth = 840.dp
private val CarNavigationRailMinContentWidth = 320.dp

internal fun appNavigationRailWidth(isCar: Boolean): Dp =
    if (isCar) CarAppNavigationRailWidth else AppNavigationRailWidth

internal fun appNavigationRailItemSpacing(isCar: Boolean): Dp =
    if (isCar) CarAppNavigationRailItemSpacing else AppNavigationRailItemSpacing

internal fun appNavigationRailIconSize(isCar: Boolean): Dp =
    if (isCar) CarAppNavigationRailIconSize else AppNavigationRailIconSize

internal fun appNavigationRailSafeSides(isCar: Boolean): WindowInsetsSides =
    if (isCar) {
        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
    } else {
        WindowInsetsSides.Horizontal
    }

internal fun appNavigationRailLabelStyle(
    isCar: Boolean,
    clean: Boolean,
    typography: Typography
): TextStyle = when {
    isCar -> typography.labelLarge
    clean -> typography.labelSmall
    else -> typography.labelMedium
}

// 在选择侧栏前消费剩余的水平安全区，侧栏内部不会再扣一次
internal fun Modifier.carNavigationInsets(uiMode: Int, safeDrawing: WindowInsets): Modifier =
    if (isCarUiMode(uiMode)) windowInsetsPadding(safeDrawing.only(WindowInsetsSides.Horizontal)) else this

internal fun shouldUseAppNavigationRail(
    smallestScreenWidthDp: Int,
    availableWidth: Dp,
    uiMode: Int = Configuration.UI_MODE_TYPE_NORMAL,
    availableHeight: Dp = Dp.Infinity
): Boolean = if (isCarUiMode(uiMode) && availableWidth > availableHeight) {
    // 横屏车机把底栏让给列表，侧栏旁至少要放得下一列小屏手机的内容
    availableWidth >= appNavigationRailWidth(true) + CarNavigationRailMinContentWidth
} else {
    smallestScreenWidthDp >= PHONE_SMALLEST_SCREEN_WIDTH_DP && availableWidth >= AppNavigationRailMinWindowWidth
}

internal fun resolveAppNavigationLayoutInsets(
    useNavigationRail: Boolean,
    baseBlurRequested: Boolean,
    bottomBarInset: Dp,
    reservedMiniPlayerHeight: Dp,
    railMiniPlayerBottomInset: Dp = 0.dp
): BottomBarLayoutInsets = if (useNavigationRail) {
    // 侧栏宿主已经消费系统底部安全区，页面只需要给迷你播放器留位置
    BottomBarLayoutInsets(0.dp, reservedMiniPlayerHeight, railMiniPlayerBottomInset)
} else {
    resolveBottomBarLayoutInsets(baseBlurRequested, bottomBarInset, reservedMiniPlayerHeight)
}

@Composable
internal fun AppAdaptiveNavigationContent(
    useNavigationRail: Boolean,
    showNowPlaying: Boolean,
    offlineMode: Boolean,
    railContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val configuration = LocalConfiguration.current
    val isCar = isCarUiMode(configuration.uiMode)
    val railWidth = appNavigationRailWidth(isCar)
    val safeModifier = if (useNavigationRail) {
        modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(appNavigationRailSafeSides(isCar))
        )
    } else modifier
    Row(safeModifier) {
        if (useNavigationRail) {
            // 侧栏由播放覆盖层自然盖住，避免覆盖层入场前突然消失或退出时突然出现
            Box(
                Modifier
                    .width(railWidth)
                    .fillMaxHeight()
                    .focusProperties { canFocus = !showNowPlaying }
                    .pointerInput(showNowPlaying) {
                        if (showNowPlaying) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                    .then(if (showNowPlaying) Modifier.clearAndSetSemantics {} else Modifier)
            ) {
                railContent()
            }
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().testTag("appNavigationContent")
        ) {
            Box(Modifier.fillMaxWidth().weight(1f)) { content() }
            if (useNavigationRail) {
                AnimatedVisibility(visible = offlineMode && !showNowPlaying) { OfflineModeBottomBanner() }
            }
        }
    }
}

@Composable
internal fun AppNavigationRail(
    presentation: AppBottomBarPresentation,
    onMainTabSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isCar = isCarUiMode(LocalConfiguration.current.uiMode)
    val railWidth = appNavigationRailWidth(isCar)
    val itemSpacing = appNavigationRailItemSpacing(isCar)
    val iconSize = appNavigationRailIconSize(isCar)
    val selectAlpha = resolveBottomBarSelectionAlpha(
        presentation.hasCustomBackground,
        presentation.alwaysUseNewTabStyle
    )
    val scrimAlpha = resolveBottomBarFallbackScrimAlpha(
        selectAlpha,
        LocalAdvancedGlassController.current.isBaseBlurRequested
    )
    val clean = NeriDesign.isClean
    val fallbackColor = if (clean) {
        MaterialTheme.colorScheme.surfaceContainerLow.copy(
            alpha = if (LocalHasCustomBackground.current) 0.62f else 0.94f
        )
    } else {
        MaterialTheme.colorScheme.background.copy(alpha = scrimAlpha)
    }
    AdvancedGlassSurface(
        // 侧栏只覆盖背景，右栏的页面 backdrop 不在侧栏的采样范围内
        role = AdvancedGlassRole.NavigationRail,
        modifier = modifier.width(railWidth).fillMaxHeight().testTag("appNavigationRail"),
        fallbackColor = fallbackColor,
        tintColor = if (clean) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        }
    ) {
        NavigationRail(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).testTag("appNavigationItemsViewport")) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(itemSpacing, Alignment.CenterVertically)
                ) {
                    presentation.items.forEach { (destination, icon) ->
                        val label = stringResource(destination.labelResId)
                        val selected = isNeriNavigationDestinationSelected(presentation.currentDestination, destination)
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                context.performHapticFeedback()
                                onMainTabSelected(destination.route)
                            },
                            icon = {
                                val railIcon = if (clean && selected) {
                                    cleanSelectedTabIcon(destination) ?: icon
                                } else {
                                    icon
                                }
                                Icon(railIcon, contentDescription = label, modifier = Modifier.size(iconSize))
                            },
                            modifier = Modifier.testTag("appNavigationItem_${destination.route}"),
                            label = {
                                if (selected || clean) {
                                    Text(label, modifier = Modifier.testTag("appNavigationLabel_${destination.route}"),
                                        style = appNavigationRailLabelStyle(isCar, clean, MaterialTheme.typography),
                                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            },
                            alwaysShowLabel = clean,
                            colors = if (clean) NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ) else NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    }
}
