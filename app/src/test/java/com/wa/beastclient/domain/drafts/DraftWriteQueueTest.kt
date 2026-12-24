package com.wa.beastclient.domain.drafts

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A paragraph used to be one disk write per letter. These pin the two things that matter: a burst
 * ends up as a single write carrying the newest text, and nothing waiting is lost when the app
 * leaves the foreground.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DraftWriteQueueTest {

    @Test
    fun `a burst of keystrokes becomes one write with the newest text`() = runTest {
        val writes = mutableListOf<Pair<String, String>>()
        val queue = DraftWriteQueue(backgroundScope, 500L) { jid, text -> writes += jid to text }
        val jid = "20100000000@s.whatsapp.net"

        val typed = "hello there"
        typed.indices.forEach { i -> queue.schedule(jid, typed.substring(0, i + 1)) }
        assertEquals("nothing is written while the typing continues", 0, writes.size)

        advanceTimeBy(600L)

        assertEquals(listOf(jid to typed), writes)
    }

    @Test
    fun `flush writes what is still waiting and cancels its timer`() = runTest {
        val writes = mutableListOf<Pair<String, String>>()
        val queue = DraftWriteQueue(backgroundScope, 500L) { jid, text -> writes += jid to text }

        queue.schedule("a", "typed a moment ago")
        queue.flush()

        assertEquals(listOf("a" to "typed a moment ago"), writes)

        advanceTimeBy(600L)
        assertEquals("the cancelled timer must not write a second time", 1, writes.size)
    }

    @Test
    fun `two chats are written separately`() = runTest {
        val writes = mutableListOf<Pair<String, String>>()
        val queue = DraftWriteQueue(backgroundScope, 500L) { jid, text -> writes += jid to text }

        queue.schedule("one", "first")
        queue.schedule("two", "second")
        advanceTimeBy(600L)

        assertEquals(listOf("one" to "first", "two" to "second"), writes)
    }
}
