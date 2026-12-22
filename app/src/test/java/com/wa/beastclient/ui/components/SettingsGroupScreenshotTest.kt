package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What a grouped settings section actually looks like, in both themes.
 *
 * The settings redesign is judged by eye, and the emulator cannot reach a paired screen, so these
 * renders are the only place the design can be looked at without a phone. They also assert the
 * structure a group has to keep: the caption, every row, and the second line where one exists.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class SettingsGroupScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Composable
    private fun SampleGroups() {
        Box(
            Modifier
                .fillMaxSize()
                .background(LocalWaColors.current.appSurface)
                .padding(16.dp)
        ) {
            WuppGroupedSection(title = "Quick actions") {
                WuppGroupedRow(
                    label = "Starred messages",
                    icon = Icons.Rounded.Star,
                    onClick = {}
                )
                WuppGroupedDivider()
                WuppGroupedRow(
                    label = "Media vault",
                    icon = Icons.Rounded.Star,
                    subtitle = "Photos and videos you kept",
                    showDot = true,
                    onClick = {}
                )
                WuppGroupedDivider()
                WuppGroupedRow(
                    label = "My QR code",
                    icon = Icons.Rounded.Star,
                    trailing = { Text("Shown") },
                    onClick = {}
                )
            }
        }
    }

    @Test
    fun theGroupInTheAmoledTheme() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h900dp-xxhdpi")
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.AMOLED, assetManager = LocalContext.current.assets) {
                SampleGroups()
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/settings_group_amoled.png")
        composeRule.onNodeWithText("QUICK ACTIONS").assertExists()
        composeRule.onNodeWithText("Starred messages").assertExists()
        composeRule.onNodeWithText("Media vault").assertExists()
        composeRule.onNodeWithText("Photos and videos you kept").assertExists()
    }

    @Test
    fun theGroupInTheLightTheme() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h900dp-xxhdpi")
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.LIGHT, assetManager = LocalContext.current.assets) {
                SampleGroups()
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/settings_group_light.png")
        composeRule.onNodeWithText("QUICK ACTIONS").assertExists()
    }
}
