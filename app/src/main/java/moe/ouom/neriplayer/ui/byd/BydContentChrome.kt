package moe.ouom.neriplayer.ui.byd

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll

/** 主标签页（首页、探索、媒体库）共享的 BYD 标题栏显示状态。 */
internal data class BydContentChrome(
    val showTitleBar: Boolean = true,
    val showHomeGreeting: Boolean = true
)

internal val LocalBydContentChrome = compositionLocalOf { BydContentChrome() }

@Composable
internal fun BydContentChromeProvider(
    showTitleBar: Boolean,
    showHomeGreeting: Boolean,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalBydContentChrome provides BydContentChrome(
            showTitleBar = showTitleBar,
            showHomeGreeting = showHomeGreeting
        ),
        content = content
    )
}

/** 隐藏标题栏时一并停用大标题栏的折叠滚动行为。 */
internal fun Modifier.bydNestedScroll(
    enabled: Boolean,
    connection: NestedScrollConnection
): Modifier = if (enabled) nestedScroll(connection) else this

/** 隐藏标题栏后页面自己避让状态栏，保留可见标题栏时的上游布局。 */
internal fun Modifier.bydStatusBarsPaddingWhen(showTitleBar: Boolean): Modifier =
    if (showTitleBar) this else statusBarsPadding()
