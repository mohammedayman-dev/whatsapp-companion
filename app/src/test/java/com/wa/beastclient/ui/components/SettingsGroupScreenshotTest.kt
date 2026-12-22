package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What a grouped settings section looks like, in both themes.
 *
 * The settings redesign is judged by eye and an unpaired emulator cannot reach a paired screen, so
 * these renders are the place the design can be looked at. Refresh with:
 *   gradle :app:testDebugUnitTest --tests "*SettingsGroupScreenshotTest" -Proborazzi.record=true
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class SettingsGroupScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun phoneSize() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-xxhdpi")
    }

    @Composable
    private fun SampleGroups() {
        Box(
            Modifier
                .fillMaxSize()
                .background(LocalWaColors.current.appSurface)
                .padding(16.dp)
        ) {
            WuppGroupedSection(title = "Quick actions") {
                WuppGroupedRow(label = "Starred messages", icon = Icons.Rounded.Star, onClick = {})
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

    private fun shoot(name: String, mode: WuppThemeMode) {
        composeRule.setContent {
            WuppTheme(themeMode = mode, assetManager = LocalContext.current.assets) {
                SampleGroups()
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/settings_group_$name.png")
    }

    @Test
    fun amoled() = shoot("amoled", WuppThemeMode.AMOLED)

    @Test
    fun light() = shoot("light", WuppThemeMode.LIGHT)
}
