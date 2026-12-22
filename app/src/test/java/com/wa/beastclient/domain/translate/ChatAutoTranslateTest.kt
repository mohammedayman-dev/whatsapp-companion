package com.wa.beastclient.domain.translate

import android.app.Application
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The per-chat switch behind "Translate messages" in contact info.
 *
 * What breaks quietly here: the switch reading on for a chat the user never turned it on for, and
 * the switch forgetting what it was set to as soon as the screen closes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ChatAutoTranslateTest {

    @Before
    fun setUp() {
        MessageTranslationManager.init(RuntimeEnvironment.getApplication())
    }

    @Test
    fun `a chat starts with automatic translation off`() {
        assertFalse(MessageTranslationManager.isChatAutoTranslate("20100000000@s.whatsapp.net"))
    }

    @Test
    fun `turning it on for one chat leaves the others alone`() {
        val mine = "20111111111@s.whatsapp.net"
        val other = "20222222222@s.whatsapp.net"

        MessageTranslationManager.setChatAutoTranslate(mine, true)

        assertTrue(MessageTranslationManager.isChatAutoTranslate(mine))
        assertFalse(MessageTranslationManager.isChatAutoTranslate(other))
    }

    @Test
    fun `turning it off again sticks`() {
        val jid = "20333333333@g.us"

        MessageTranslationManager.setChatAutoTranslate(jid, true)
        MessageTranslationManager.setChatAutoTranslate(jid, false)

        assertFalse(MessageTranslationManager.isChatAutoTranslate(jid))
    }

    @Test
    fun `a blank chat id is never on`() {
        MessageTranslationManager.setChatAutoTranslate("   ", true)

        assertFalse(MessageTranslationManager.isChatAutoTranslate("   "))
    }
}
