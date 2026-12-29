package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.core.linkpreview.LinkPreviewData
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.domain.stealth.ChatTextDirection
import com.wa.beastclient.domain.stealth.GlobalStealthConfig
import com.wa.beastclient.ui.components.rememberWuppBackdropState
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The real message composer, rendered on its own in both themes, over a coloured band that stands
 * in for a chat wallpaper. This is how the new look gets judged before it reaches a phone: the
 * composer is the part of the redesign with the most moving pieces, and a diff cannot show whether
 * the mic circle reads right or whether the bar floats or sits flat.
 *
 * Screenshots go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ComposerScreenshotTest(private val dark: Boolean) {
    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dark={0}")
        fun params(): List<Array<Any>> = listOf(arrayOf<Any>(true), arrayOf<Any>(false))
    }

    private class RecordingActions : ChatComposerActions {
        val sent = mutableListOf<String>()
        override fun saveDraft(chatJid: String, text: String) = Unit
        override fun sendText(
            chatJid: String,
            text: String,
            quoted: MessageEntity?,
            ghostMentionEveryone: Boolean,
            allowUnsavedColdStart: Boolean,
            explicitMentionsCsv: String,
            linkPreview: LinkPreviewData?
        ) {
            sent += text
        }

        override fun toggleVoiceRecording(chatJid: String, start: Boolean, allowUnsavedColdStart: Boolean) = Unit
    }

    @Test
    fun rendersTheComposer() {
        RuntimeEnvironment.setQualifiers("en-w360dp-h740dp-xxhdpi")
        val state = ChatScreenState()
        val actions = RecordingActions()
        composeRule.setContent {
            WuppTheme(
                themeMode = if (dark) WuppThemeMode.AMOLED else WuppThemeMode.LIGHT,
                assetManager = LocalContext.current.assets
            ) {
                val colors = LocalWaColors.current
                val scope = rememberCoroutineScope()
                Box(
                        modifier = Modifier.fillMaxSize().background(colors.chatCanvas),
                        contentAlignment = androidx.compose.ui.Alignment.BottomCenter
                    ) {
                    ChatComposer(
                        screenState = state,
                        actions = actions,
                        chatJid = "201000000000@s.whatsapp.net",
                        chat = null,
                        stealthConfig = GlobalStealthConfig(),
                        canSendOutbound = true,
                        allowUnsavedColdStartFlag = true,
                        hasDraftText = false,
                        chatTextDirection = ChatTextDirection.AUTO,
                        listState = LazyListState(),
                        scope = scope,
                        runWithOutboundGuard = { action -> action() },
                        draftFocusRequester = FocusRequester(),
                        draftInteractionSource = androidx.compose.foundation.interaction.MutableInteractionSource(),
                        keyboardController = null,
                        activeDraftLinkPreview = null,
                        pendingMentions = mutableMapOf(),
                        wallpaperBackdropState = rememberWuppBackdropState(),
                        onOpenCameraOrRequestPermission = {},
                        onKeyboardImage = { _, _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/outputs/roborazzi/composer_${if (dark) "dark" else "light"}.png"
        )
    }
}
