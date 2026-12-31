package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.core.service.BridgeStatus
import com.wa.beastclient.data.db.ChatEntity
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
 * The chat top bar on its own, in English and in Arabic, in both themes.
 *
 * A floating bar with a back pill and call buttons is the one place where Arabic can mirror
 * something that should not mirror, so both directions get a render before the shape changes.
 *
 * Screenshots go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ChatTopBarScreenshotTest(
    private val dark: Boolean,
    private val arabic: Boolean,
    private val longName: Boolean
) {
    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dark={0}, arabic={1}, long={2}")
        fun params(): List<Array<Any>> = listOf(
            arrayOf<Any>(true, false, false),
            arrayOf<Any>(false, false, false),
            arrayOf<Any>(true, true, false),
            arrayOf<Any>(false, true, false),
            // A full name on a 360dp screen, the worst case for the bar's title.
            arrayOf<Any>(false, false, true),
            arrayOf<Any>(false, true, true)
        )
    }

    private fun sampleChat() = ChatEntity(
        jid = "201000000000@s.whatsapp.net",
        name = when {
            arabic && longName -> "عبد الرحمن محمد الحسن الطيب"
            arabic -> "مريم عبد الرحمن"
            longName -> "Abdulrahman Mohammed Al-Hassan"
            else -> "Mariam Abdelrahman"
        },
        aboutText = if (arabic) "متاحة" else "Available",
        isGroup = false
    )

    @Test
    fun rendersTheTopBar() {
        RuntimeEnvironment.setQualifiers(
            if (arabic) "ar-w360dp-h740dp-xxhdpi" else "en-w360dp-h740dp-xxhdpi"
        )
        val chat = sampleChat()
        composeRule.setContent {
            WuppTheme(
                themeMode = if (dark) WuppThemeMode.AMOLED else WuppThemeMode.LIGHT,
                assetManager = LocalContext.current.assets
            ) {
                val colors = LocalWaColors.current
                Box(
                    modifier = Modifier.fillMaxSize().background(colors.chatCanvas),
                    contentAlignment = androidx.compose.ui.Alignment.TopCenter
                ) {
                    ChatTopBar(
                        actions = object : ChatTopBarActions {
                            override fun toggleChannelMute(chatJid: String, currentlyMuted: Boolean) = Unit
                            override fun markRead(chatJid: String) = Unit
                            override fun togglePin(chat: ChatEntity) = Unit
                            override fun toggleFavorite(chat: ChatEntity) = Unit
                            override fun setMuted(chatJid: String, muted: Boolean) = Unit
                            override fun setHideNames(chatJid: String, hide: Boolean) = Unit
                        },
                        chatJid = chat.jid,
                        chat = chat,
                        contact = null,
                        groupMembers = emptyList(),
                        stealthConfig = GlobalStealthConfig(),
                        bridgeStatus = BridgeStatus(
                            engineReady = true,
                            isLoggedIn = true,
                            connectionState = "CONNECTED"
                        ),
                        participantMeta = emptyMap(),
                        chatsByJid = emptyMap(),
                        senderPushByJid = emptyMap(),
                        typingSenderNameState = mutableStateOf(""),
                        translationStates = emptyMap(),
                        unreadChatsCount = 3,
                        isChannel = false,
                        isMetaAiChat = false,
                        isBotChat = false,
                        showSeconds = false,
                        use24Hour = true,
                        wallpaperBackdropState = rememberWuppBackdropState(),
                        showProfilePhotoLightbox = false,
                        initiateCall = {},
                        startChatTranslation = {},
                        onShowProfilePhoto = {},
                        onBack = {},
                        onOpenContactInfo = {},
                        screenState = ChatScreenState()
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/outputs/roborazzi/topbar_${if (dark) "dark" else "light"}_" +
                "${if (arabic) "ar" else "en"}${if (longName) "_long" else ""}.png"
        )
    }
}
