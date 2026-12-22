package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.wa.beastclient.domain.translate.TranslationFailure
import com.wa.beastclient.domain.translate.TranslationState
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.domain.translate.TranslationFailure
import com.wa.beastclient.domain.translate.TranslationState
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The two pieces of the translation feature the user actually touches: the language sheet that
 * asks where to translate into, and the translated line under a message.
 *
 * Frames go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class TranslationUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `every offered language is listed once with a real code`() {
        val codes = translationLanguageOptions.map { it.code }

        assertEquals("a duplicate code would pick the wrong language", codes.size, codes.toSet().size)
        assertTrue(codes.all { it.length == 2 && it.all(Char::isLowerCase) })
        assertTrue(codes.containsAll(listOf("en", "ar")))
        assertTrue(translationLanguageOptions.all { it.label.isNotBlank() })
    }

    @Test
    fun `picking a language hands back its ml kit code`() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h760dp-xxhdpi")
        var picked: String? = null
        var dismissed = false

        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = LocalContext.current.assets
            ) {
                Box(Modifier.fillMaxSize()) {
                    TranslationLanguageDialog(
                        currentLanguageCode = "ar",
                        onPick = { picked = it },
                        onDismiss = { dismissed = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // The language already chosen is in the list too, so the user can see what is active.
        translationLanguageOptions.forEach { option ->
            composeRule.onAllNodesWithText(option.label).onFirst().assertExists()
        }
        captureScreenRoboImage("build/outputs/roborazzi/translation_language_dialog.png")

        composeRule.onAllNodesWithText("Français").onFirst().performClick()
        composeRule.waitForIdle()

        assertEquals("fr", picked)
        assertFalse("picking a language must not also close the sheet", dismissed)
    }

        @Test
    fun `a finished translation shows under the message with a labelled show original`() {
        var toggles = 0

        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = LocalContext.current.assets
            ) {
                Box(Modifier.fillMaxSize()) {
                    TranslatedMessageBlock(
                        state = TranslationState.Ready("Hello, how are you?", "en"),
                        isOutgoing = false,
                        showOriginal = false,
                        onToggleOriginal = { toggles++ },
                        onRetry = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Hello, how are you?").assertExists()
        composeRule.onNodeWithText("Show original").assertExists()
        captureScreenRoboImage("build/outputs/roborazzi/translated_message_block.png")

        composeRule.onNodeWithText("Show original").performClick()
        composeRule.waitForIdle()

        assertEquals(1, toggles)
    }

    @Test
    fun `a translation that failed says why and offers a retry`() {
        var retries = 0

        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = LocalContext.current.assets
            ) {
                Box(Modifier.fillMaxSize()) {
                    TranslatedMessageBlock(
                        state = TranslationState.Failed(TranslationFailure.NO_NETWORK),
                        isOutgoing = true,
                        showOriginal = false,
                        onToggleOriginal = {},
                        onRetry = { retries++ }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Retry").assertExists()
        captureScreenRoboImage("build/outputs/roborazzi/translated_message_failed.png")

        composeRule.onNodeWithText("Retry").performClick()
        composeRule.waitForIdle()

        assertEquals(1, retries)
    }

    @Test
    fun `a message already in the target language says so instead of translating`() {
        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = LocalContext.current.assets
            ) {
                Box(Modifier.fillMaxSize()) {
                    TranslatedMessageBlock(
                        state = TranslationState.AlreadyInLanguage("ar"),
                        isOutgoing = false,
                        showOriginal = false,
                        onToggleOriginal = {},
                        onRetry = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Already in العربية").assertExists()
    }
}
