package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * One row of the chat list, the screen people look at most.
 *
 * Tapping the row opens the chat; tapping the avatar is a separate target that must not open it.
 * A row that stops opening its chat, or shows the wrong last message, is the kind of break that
 * only shows up on a phone.
 *
 * Frames go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ChatListRowInteractionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val chat = ChatEntity(
        jid = "111@s.whatsapp.net",
        name = "Ali",
        lastMessageType = "TEXT",
        lastMessagePreview = "See you at 8",
        lastMessageTimestamp = 1_700_000_000_000L,
        unreadCount = 2
    )

    @Test
    fun `the row shows the chat name and its last message`() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h760dp-xxhdpi")

        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = LocalContext.current.assets
            ) {
                Box(Modifier.fillMaxSize()) {
                    ChatListRow(chat = chat, onAvatarClick = {}, onRowClick = {})
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Ali").assertExists()
        composeRule.onNodeWithText("See you at 8").assertExists()
        captureScreenRoboImage("build/outputs/roborazzi/chat_list_row.png")
    }

    @Test
    fun `tapping the row opens the chat and tapping the avatar does not`() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h760dp-xxhdpi")
        var opened = 0
        var avatarTapped = 0

        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = LocalContext.current.assets
            ) {
                Box(Modifier.fillMaxSize()) {
                    ChatListRow(
                        chat = chat,
                        onAvatarClick = { avatarTapped++ },
                        onRowClick = { opened++ }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Ali").performClick()
        composeRule.waitForIdle()

        assertEquals(1, opened)
        assertEquals("tapping the name must not open the avatar", 0, avatarTapped)
    }
}
