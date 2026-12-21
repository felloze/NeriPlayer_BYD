package moe.ouom.neriplayer.ui.screen.tab.settings.appearance

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import moe.ouom.neriplayer.data.model.settings.appearance.UiStyle
import moe.ouom.neriplayer.data.settings.generated.AutoSettingsKeys
import moe.ouom.neriplayer.data.settings.generated.AutoSettingsMetadata
import moe.ouom.neriplayer.ui.theme.NeriTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w360dp-h1000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsTitleBarCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val application = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun rowAndSwitchToggleTheTitleBarSetting() {
        val changes = mutableListOf<Boolean>()
        var checked by mutableStateOf(false)
        composeRule.setContent {
            NeriTheme(
                followSystemDark = false,
                forceDark = false,
                dynamicColor = false,
                seedColorHex = "885522",
                uiStyle = UiStyle.Material,
                animateColors = false
            ) {
                SettingsTitleBarCard(
                    checked = checked,
                    onCheckedChange = { enabled ->
                        changes += enabled
                        checked = enabled
                    },
                    highlightTargetId = null,
                    highlightPulse = 0,
                    onHighlightFinished = null
                )
            }
        }

        val title = application.getString(
            AutoSettingsMetadata.requireSetting(AutoSettingsKeys.HOME_TITLE_BAR_VISIBLE).titleRes
        )
        switch(title).assertIsOff()
        composeRule.onNodeWithText(title).performClick()
        composeRule.waitForIdle()
        switch(title).assertIsOn()
        switch(title).performClick()
        composeRule.waitForIdle()
        switch(title).assertIsOff()
        assertEquals(listOf(true, false), changes)
    }

    private fun switch(title: String) = composeRule.onNodeWithText(title)
        .onChildren()
        .filterToOne(isToggleable())
}
