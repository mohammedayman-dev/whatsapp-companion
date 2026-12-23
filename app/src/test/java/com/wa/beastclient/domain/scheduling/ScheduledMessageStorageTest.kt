package com.wa.beastclient.domain.scheduling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What the queue keeps between restarts. A message that failed twice has to come back knowing it
 * failed twice, or the retry count resets every time the app is opened and the backoff never
 * reaches its end. Rows written by the build before the count existed have to come back too, as
 * never tried, rather than disappearing or landing on attempt zero with a reason attached.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScheduledMessageStorageTest {

    @Test
    fun aRetryingMessageKeepsItsAttemptCountAndReasonAcrossARestart() {
        val item = ScheduledMessage(
            id = "sched-1",
            chatJid = "201035186011@s.whatsapp.net",
            chatTitle = "Alice",
            text = "Happy birthday!",
            scheduledEpochMs = 1_700_000_030_000L,
            status = ScheduledStatus.PENDING,
            retryCount = 2,
            failureReason = "Companion not connected"
        )

        val back = ScheduledMessageManager.decodeMessagesJson(
            ScheduledMessageManager.encodeMessagesJson(listOf(item))
        ).single()

        assertEquals("sched-1", back.id)
        assertEquals("201035186011@s.whatsapp.net", back.chatJid)
        assertEquals(1_700_000_030_000L, back.scheduledEpochMs)
        assertEquals(ScheduledStatus.PENDING, back.status)
        assertEquals(2, back.retryCount)
        assertEquals("Companion not connected", back.failureReason)
    }

    @Test
    fun aRowFromBeforeRetriesExistedReadsBackAsNeverTried() {
        val oldRow = """
            [{"id":"old-1","chatJid":"123@s.whatsapp.net","chatTitle":"Bob",
              "text":"See you","scheduledEpochMs":1700000000000,"repeatType":"ONCE",
              "status":"FAILED","createdAtMs":1699999990000,"lastTriggeredAtMs":1700000000000,
              "failureReason":"Companion not connected","customDaysOfWeek":[]}]
        """.trimIndent()

        val back = ScheduledMessageManager.decodeMessagesJson(oldRow).single()

        assertEquals("old-1", back.id)
        assertEquals(ScheduledStatus.FAILED, back.status)
        assertEquals(0, back.retryCount)
        assertEquals("Companion not connected", back.failureReason)
    }

    @Test
    fun aMessageThatGaveUpKeepsItsLastReasonAndItsAttempts() {
        val failed = ScheduledMessage(
            id = "sched-2",
            chatJid = "123@s.whatsapp.net",
            text = "Later",
            scheduledEpochMs = 1_700_000_000_000L,
            status = ScheduledStatus.FAILED,
            retryCount = ScheduledSendPolicy.MAX_ATTEMPTS,
            failureReason = "Offline - message not sent to WhatsApp"
        )

        val back = ScheduledMessageManager.decodeMessagesJson(
            ScheduledMessageManager.encodeMessagesJson(listOf(failed))
        ).single()

        assertEquals(ScheduledStatus.FAILED, back.status)
        assertEquals(ScheduledSendPolicy.MAX_ATTEMPTS, back.retryCount)
        assertEquals("Offline - message not sent to WhatsApp", back.failureReason)
    }

    @Test
    fun anEmptyQueueReadsBackAsAnEmptyQueue() {
        assertEquals(emptyList<ScheduledMessage>(), ScheduledMessageManager.decodeMessagesJson("[]"))
        assertEquals(emptyList<ScheduledMessage>(), ScheduledMessageManager.decodeMessagesJson(null))
        assertEquals(emptyList<ScheduledMessage>(), ScheduledMessageManager.decodeMessagesJson("not json"))
        assertNull(ScheduledMessageManager.decodeMessagesJson("[]").firstOrNull())
    }
}
