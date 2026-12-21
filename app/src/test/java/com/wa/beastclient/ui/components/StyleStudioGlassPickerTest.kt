package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.wa.beastclient.ui.icons.WuppIconPack
import com.wa.beastclient.ui.theme.WuppBubbleStyle
import com.wa.beastclient.ui.theme.WuppGlassIntensity
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import com.wa.beastclient.ui.theme.WuppTickStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The glass strength picker in the look settings.
 *
 * This is the control that decides how much blur and how thin the tint is across the whole app,
 * so the two things that matter are that every level is offered and that tapping one hands the
 * chosen level back to the screen that saves it.
 *
 * Frames go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class StyleStudioGlassPickerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `every glass level is offered and the picked one is reported`() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h1200dp-xxhdpi")
        var picked: WuppGlassIntensity? = null

        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = LocalContext.current.assets
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    StyleStudioSection(
                        iconPack = WuppIconPack.AUTO,
                        onSelectIconPack = {},
                        tickStyle = WuppTickStyle.AUTO,
                        onSelectTickStyle = {},
                        bubbleStyle = WuppBubbleStyle.AUTO,
                        onSelectBubbleStyle = {},
                        themeMode = WuppThemeMode.AMOLED,
                        glassIntensity = WuppGlassIntensity.BALANCED,
                        onSelectGlassIntensity = { picked = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        WuppGlassIntensity.entries.forEach { level ->
            assertTrue("the ${level.storageKey} level has no label", level.label.isNotBlank())
            composeRule.onAllNodesWithText(level.label).onFirst().assertExists()
        }
        captureScreenRoboImage("build/outputs/roborazzi/style_studio_glass_picker.png")

        composeRule.onAllNodesWithText(WuppGlassIntensity.SUBTLE.label)
            .onFirst()
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(WuppGlassIntensity.SUBTLE, picked)
    }

    @Test
    fun `the picker is not drawn when the screen has nothing to save it to`() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h1200dp-xxhdpi")

        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = LocalContext.current.assets
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    StyleStudioSection(
                        iconPack = WuppIconPack.AUTO,
                        onSelectIconPack = {},
                        tickStyle = WuppTickStyle.AUTO,
                        onSelectTickStyle = {},
                        bubbleStyle = WuppBubbleStyle.AUTO,
                        onSelectBubbleStyle = {},
                        onSelectGlassIntensity = null
                    )
                }
            }
        }
        composeRule.waitForIdle()

        WuppGlassIntensity.entries.forEach { level ->
            val found = composeRule.onAllNodesWithText(level.label).fetchSemanticsNodes()
            assertTrue("glass should be hidden, found ${level.storageKey}", found.isEmpty())
        }
    }
}
