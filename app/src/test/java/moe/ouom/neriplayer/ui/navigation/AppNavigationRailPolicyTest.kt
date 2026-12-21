package moe.ouom.neriplayer.ui.navigation

import android.content.res.Configuration
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.material3.Typography
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.ouom.neriplayer.ui.BottomBarLayoutInsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNavigationRailPolicyTest {
    @Test
    fun `car windows use available width even with a short screen or night mode`() {
        val car = Configuration.UI_MODE_TYPE_CAR or Configuration.UI_MODE_NIGHT_YES
        assertTrue(shouldUseAppNavigationRail(360, 800.dp, car, 360.dp))
        assertTrue(shouldUseAppNavigationRail(320, 533.dp, car, 320.dp))
        assertTrue(shouldUseAppNavigationRail(320, 440.dp, car, 320.dp))
        assertFalse(shouldUseAppNavigationRail(320, 439.dp, car, 320.dp))
        assertFalse(shouldUseAppNavigationRail(480, 480.dp, car, 720.dp))
        assertFalse(shouldUseAppNavigationRail(360, 800.dp, Configuration.UI_MODE_TYPE_NORMAL, 360.dp))
    }

    @Test
    fun `car rail uses wider geometry and larger item spacing`() {
        assertEquals(96.dp, appNavigationRailWidth(false))
        assertEquals(120.dp, appNavigationRailWidth(true))
        assertEquals(8.dp, appNavigationRailItemSpacing(false))
        assertEquals(24.dp, appNavigationRailItemSpacing(true))
    }

    @Test
    fun `car rail enlarges icons and labels while keeping tablet and phone sizes`() {
        assertEquals(24.dp, appNavigationRailIconSize(false))
        assertEquals(28.dp, appNavigationRailIconSize(true))
        val typography = Typography()
        assertEquals(14.sp, appNavigationRailLabelStyle(true, false, typography).fontSize)
        assertEquals(14.sp, appNavigationRailLabelStyle(true, true, typography).fontSize)
        assertEquals(typography.labelMedium, appNavigationRailLabelStyle(false, false, typography))
        assertEquals(typography.labelSmall, appNavigationRailLabelStyle(false, true, typography))
    }

    @Test
    fun `only sufficiently wide tablet windows use the rail`() {
        assertTrue(shouldUseAppNavigationRail(800, 1280.dp))
        assertTrue(shouldUseAppNavigationRail(600, 840.dp))
        assertFalse(shouldUseAppNavigationRail(360, 1280.dp))
        assertFalse(shouldUseAppNavigationRail(800, 839.dp))
    }

    @Test
    fun `wide portrait tablet windows use the rail regardless of orientation`() {
        // 12.9 inch class tablet in portrait: 1024dp wide, smallest width 1024dp
        assertTrue(shouldUseAppNavigationRail(1024, 1024.dp))
        // typical 11 inch tablet in portrait stays below the rail width
        assertFalse(shouldUseAppNavigationRail(800, 800.dp))
        // split-screen tablet window narrower than the rail threshold
        assertFalse(shouldUseAppNavigationRail(800, 640.dp))
    }

    @Test
    fun `rail content reserves only the visible mini player after safe area consumption`() {
        for (blur in listOf(false, true)) {
            assertEquals(
                BottomBarLayoutInsets(0.dp, 64.dp, 0.dp),
                resolveAppNavigationLayoutInsets(true, blur, 80.dp, 64.dp)
            )
            assertEquals(
                BottomBarLayoutInsets(0.dp, 0.dp, 0.dp),
                resolveAppNavigationLayoutInsets(true, blur, 80.dp, 0.dp)
            )
        }
    }

    @Test
    fun `bottom navigation keeps the existing opaque and glass insets`() {
        assertEquals(
            BottomBarLayoutInsets(80.dp, 64.dp, 0.dp),
            resolveAppNavigationLayoutInsets(false, false, 80.dp, 64.dp)
        )
        assertEquals(
            BottomBarLayoutInsets(0.dp, 144.dp, 80.dp),
            resolveAppNavigationLayoutInsets(false, true, 80.dp, 64.dp)
        )
    }

    @Test
    fun `rail keeps car dock inset but lets normal landscape use the gesture area`() {
        assertEquals(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
            appNavigationRailSafeSides(isCar = true)
        )
        assertEquals(WindowInsetsSides.Horizontal, appNavigationRailSafeSides(isCar = false))
        assertEquals(
            BottomBarLayoutInsets(0.dp, 64.dp, 24.dp),
            resolveAppNavigationLayoutInsets(
                useNavigationRail = true,
                baseBlurRequested = false,
                bottomBarInset = 80.dp,
                reservedMiniPlayerHeight = 64.dp,
                railMiniPlayerBottomInset = 24.dp
            )
        )
    }
}
