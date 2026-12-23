package com.wa.beastclient.domain.scheduling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * The rules around a message's due time: which messages go out now, what a send that went through
 * does to one, and what a send that did not do instead.
 *
 * These are the cases that used to be wrong or untested: a message that failed was marked failed
 * and never tried again, and nothing checked that a cancelled message stops being due.
 */
class ScheduledSendPolicyTest {

    private fun message(
        id: String = "sched-1",
        dueMs: Long,
        status: ScheduledStatus = ScheduledStatus.PENDING,
        repeatType: ScheduledRepeatType = ScheduledRepeatType.ONCE,
        customDays: List<Int> = emptyList(),
        retryCount: Int = 0
    ) = ScheduledMessage(
        id = id,
        chatJid = "201035186011@s.whatsapp.net",
        chatTitle = "Alice",
        text = "Happy birthday!",
        scheduledEpochMs = dueMs,
        repeatType = repeatType,
        customDaysOfWeek = customDays,
        status = status,
        retryCount = retryCount
    )

    private val now = 1_700_000_000_000L

    // --- due time ---------------------------------------------------------------------------

    @Test
    fun isDue_trueOnlyForAPendingMessageAtOrPastItsTime() {
        assertTrue(ScheduledSendPolicy.isDue(message(dueMs = now), now))
        assertTrue(ScheduledSendPolicy.isDue(message(dueMs = now - 1L), now))
        assertFalse(ScheduledSendPolicy.isDue(message(dueMs = now + 1L), now))
    }

    @Test
    fun isDue_falseForAPendingMessageThatWasPaused() {
        assertFalse(
            ScheduledSendPolicy.isDue(
                message(dueMs = now - 60_000L, status = ScheduledStatus.PAUSED),
                now
            )
        )
    }

    @Test
    fun dueMessages_picksOnlyWhatIsDueAndLeavesItInTimeOrder() {
        val list = listOf(
            message(id = "later", dueMs = now + 60_000L),
            message(id = "second", dueMs = now - 1_000L),
            message(id = "first", dueMs = now - 5_000L),
            message(id = "already-sent", dueMs = now - 9_000L, status = ScheduledStatus.SENT),
            message(id = "failed", dueMs = now - 9_000L, status = ScheduledStatus.FAILED)
        )

        val due = ScheduledSendPolicy.dueMessages(list, now)

        assertEquals(listOf("first", "second"), due.map { it.id })
    }

    // --- a send that went through -----------------------------------------------------------

    @Test
    fun afterSuccess_onceIsSentAndForgetsItsAttempts() {
        val sent = ScheduledSendPolicy.afterSuccess(message(dueMs = now, retryCount = 3), now)

        assertEquals(ScheduledStatus.SENT, sent.status)
        assertEquals(now, sent.lastTriggeredAtMs)
        assertEquals(0, sent.retryCount)
        assertNull(sent.failureReason)
    }

    @Test
    fun afterSuccess_dailyMovesToTheNextDayAndStaysPending() {
        val today9 = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 24, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val noon = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 24, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val next = ScheduledSendPolicy.afterSuccess(
            message(dueMs = today9, repeatType = ScheduledRepeatType.DAILY, retryCount = 2),
            noon
        )

        assertEquals(ScheduledStatus.PENDING, next.status)
        assertEquals(0, next.retryCount)
        assertEquals(noon, next.lastTriggeredAtMs)
        val nextCal = Calendar.getInstance().apply { timeInMillis = next.scheduledEpochMs }
        assertEquals(25, nextCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, nextCal.get(Calendar.HOUR_OF_DAY))
        assertTrue(next.scheduledEpochMs > noon)
    }

    @Test
    fun afterSuccess_customDaysWithNoDayChosenIsSentRatherThanLeftPending() {
        val done = ScheduledSendPolicy.afterSuccess(
            message(
                dueMs = now,
                repeatType = ScheduledRepeatType.CUSTOM_DAYS,
                customDays = emptyList()
            ),
            now
        )

        assertEquals(ScheduledStatus.SENT, done.status)
        assertNull(ScheduledSendPolicy.dueMessages(listOf(done), now + 1_000_000L).firstOrNull())
    }

    // --- a send that did not go through -----------------------------------------------------

    @Test
    fun afterFailure_firstFailureWaitsThirtySecondsAndSaysWhy() {
        val retrying = ScheduledSendPolicy.afterFailure(
            message(dueMs = now),
            now,
            "Companion not connected"
        )

        assertEquals(ScheduledStatus.PENDING, retrying.status)
        assertEquals(1, retrying.retryCount)
        assertEquals(now + 30_000L, retrying.scheduledEpochMs)
        assertEquals("Companion not connected", retrying.failureReason)
        assertFalse(ScheduledSendPolicy.isDue(retrying, now))
    }

    @Test
    fun afterFailure_theGapGrowsWithEachAttempt() {
        var item = message(dueMs = now)
        var at = now
        val gaps = mutableListOf<Long>()

        repeat(ScheduledSendPolicy.MAX_ATTEMPTS - 1) {
            val next = ScheduledSendPolicy.afterFailure(item, at, "offline")
            gaps += next.scheduledEpochMs - at
            at = next.scheduledEpochMs
            item = next
        }

        assertEquals(listOf(30_000L, 120_000L, 600_000L, 1_800_000L), gaps)
        assertEquals(ScheduledStatus.PENDING, item.status)
        assertEquals(4, item.retryCount)
    }

    @Test
    fun afterFailure_lastAttemptIsFailedForGoodAndKeepsTheReason() {
        var item = message(dueMs = now)
        var at = now
        repeat(ScheduledSendPolicy.MAX_ATTEMPTS - 1) {
            item = ScheduledSendPolicy.afterFailure(item, at, "offline")
            at = item.scheduledEpochMs
        }

        val failed = ScheduledSendPolicy.afterFailure(item, at, "Companion not connected")

        assertEquals(ScheduledStatus.FAILED, failed.status)
        assertEquals(ScheduledSendPolicy.MAX_ATTEMPTS, failed.retryCount)
        assertEquals("Companion not connected", failed.failureReason)
    }

    @Test
    fun afterFailure_aMessageThatGaveUpNeverGoesOutLater() {
        var item = message(dueMs = now)
        var at = now
        repeat(ScheduledSendPolicy.MAX_ATTEMPTS) {
            item = ScheduledSendPolicy.afterFailure(item, at, "offline")
            at += 1_000_000L
        }

        assertEquals(ScheduledStatus.FAILED, item.status)
        assertTrue(ScheduledSendPolicy.dueMessages(listOf(item), at + 86_400_000L).isEmpty())
    }

    @Test
    fun backoffMs_isCappedSoItNeverWaitsLongerThanAnHour() {
        assertEquals(30_000L, ScheduledSendPolicy.backoffMs(1))
        assertEquals(3_600_000L, ScheduledSendPolicy.backoffMs(99))
        assertEquals(30_000L, ScheduledSendPolicy.backoffMs(0))
    }

    // --- cancelling -------------------------------------------------------------------------

    @Test
    fun cancel_dropsTheMessageSoNothingIsLeftToFire() {
        val queue = listOf(
            message(id = "keep", dueMs = now - 1_000L),
            message(id = "drop", dueMs = now - 1_000L)
        )

        val after = ScheduledSendPolicy.cancel(queue, "drop")

        assertEquals(listOf("keep"), after.map { it.id })
        assertEquals(listOf("keep"), ScheduledSendPolicy.dueMessages(after, now).map { it.id })
    }

    @Test
    fun cancel_leavesTheRestOfTheQueueUntouched() {
        val other = message(id = "other", dueMs = now + 60_000L, retryCount = 2)
        val queue = listOf(message(id = "drop", dueMs = now), other)

        val after = ScheduledSendPolicy.cancel(queue, "drop")

        assertEquals(listOf(other), after)
        assertEquals(2, after.single().retryCount)
    }

    @Test
    fun cancel_anIdThatIsNotThereChangesNothing() {
        val queue = listOf(message(id = "keep", dueMs = now))

        assertEquals(queue, ScheduledSendPolicy.cancel(queue, "missing"))
    }
}
