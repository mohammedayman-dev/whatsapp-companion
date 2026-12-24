package com.wa.beastclient.domain.translate

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The crash that took the app down on a real phone: ML Kit's language-id client failed to come up,
 * the exception came straight out of the translate call, and the app died on the main thread with
 * a stack of one-letter names. Nothing the engine throws may leave this class as an exception,
 * whatever the engine does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TranslateFailureTest {

    @Before
    fun setUp() {
        MessageTranslationManager.init(RuntimeEnvironment.getApplication())
    }

    @After
    fun tearDown() {
        MessageTranslationManager.detectorForTest = null
        MessageTranslationManager.hideAllTranslations()
    }

    @Test
    fun `a detector that throws becomes a failure line, not a crash`() = runBlocking {
        MessageTranslationManager.detectorForTest = {
            throw NullPointerException(
                "Attempt to read from field 'eq9 ub4.b' on a null object reference"
            )
        }

        val state = MessageTranslationManager.translateMessage("crashing-message", "hello there")

        assertTrue("a thrown detector must come back as a state", state is TranslationState.Failed)
        assertEquals(state, MessageTranslationManager.stateOf("crashing-message"))
    }

    @Test
    fun `a conversation that throws comes back as zero, not an exception`() = runBlocking {
        MessageTranslationManager.detectorForTest = { throw IllegalStateException("no detector") }

        val translated = MessageTranslationManager.translateConversation(listOf("chat-message" to "hello there"))

        assertEquals(0, translated)
        assertTrue(
            "the failure must still be drawn under the message",
            MessageTranslationManager.stateOf("chat-message") is TranslationState.Failed
        )
    }

    @Test
    fun `the call the chat makes never throws`() = runBlocking {
        MessageTranslationManager.detectorForTest = { throw NullPointerException("Attempt to read from field 'eq9 ub4.b'") }

        MessageTranslationManager.translateMessageOrReport("tapped-message", "hello there")

        assertTrue(MessageTranslationManager.stateOf("tapped-message") is TranslationState.Failed)
    }

    @Test
    fun `a message with no text says so instead of failing`() = runBlocking {
        val state = MessageTranslationManager.translateMessage("empty-message", "   ")

        assertEquals(TranslationState.Failed(TranslationFailure.NOTHING_TO_TRANSLATE), state)
    }
}
