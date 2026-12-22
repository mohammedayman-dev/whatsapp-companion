package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.domain.translate.TranslationState
import com.wa.beastclient.ui.components.TranslatedMessageBlock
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
 * Pictures of the translation feature: the translate row inside the long-press message menu, and a
 * translated message drawn under its own text with the labelled Show original control.
 *
 * These render the same composables the app uses, not a mock-up.
 *
 * Refresh with:
 *   gradle :app:testDebugUnitTest --tests "*TranslateScreenshotTest" -Proborazzi.record=true
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class TranslateScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun phoneSize() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-xxhdpi")
    }

    @Test
    fun translateRowInTheMessageMenu() {
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.AMOLED, assetManager = LocalContext.current.assets) {
                val colors = LocalWaColors.current
                Box(modifier = Modifier.fillMaxSize().background(colors.appSurface).padding(28.dp)) {
                    Column(
                        modifier = Modifier
                            .width(196.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(colors.elevatedBar)
                            .padding(vertical = 10.dp)
                    ) {
                        ContextMenuActionRow(SelectionBarAction.REPLY, "Reply", colors.textPrimary) {}
                        ContextMenuActionRow(SelectionBarAction.COPY, "Copy", colors.textPrimary) {}
                        ContextMenuActionRow(SelectionBarAction.TRANSLATE, "Translate", colors.textPrimary) {}
                        ContextMenuActionRow(SelectionBarAction.DELETE, "Delete", colors.textPrimary) {}
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/translate_menu_row.png")
    }

    @Test
    fun translatedBubbleWithShowOriginal() {
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.AMOLED, assetManager = LocalContext.current.assets) {
                val colors = LocalWaColors.current
                Box(modifier = Modifier.fillMaxSize().background(colors.appSurface).padding(16.dp)) {
                    Column {
                        Bubble(colors.incomingBubble) {
                            Text("Good morning, see you at nine", color = colors.textPrimary)
                            TranslatedMessageBlock(
                                state = TranslationState.Ready("صباح الخير، أراك في التاسعة", "ar"),
                                isOutgoing = false,
                                showOriginal = false,
                                onToggleOriginal = {},
                                onRetry = {}
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Bubble(colors.incomingBubble) {
                            Text("Good morning, see you at nine", color = colors.textPrimary)
                            TranslatedMessageBlock(
                                state = TranslationState.Ready("صباح الخير، أراك في التاسعة", "ar"),
                                isOutgoing = false,
                                showOriginal = true,
                                onToggleOriginal = {},
                                onRetry = {}
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/translate_bubble_show_original.png")
    }

    @androidx.compose.runtime.Composable
    private fun Bubble(background: androidx.compose.ui.graphics.Color, content: @androidx.compose.runtime.Composable () -> Unit) {
        Box(
            modifier = Modifier
                .width(300.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(background)
                .padding(10.dp)
        ) {
            Column { content() }
        }
    }
}
