package com.wa.beastclient.domain.scheduling

/**
 * What happens to a scheduled message around its due time: which messages are due, what a send
 * that went through does to one, and what a send that did not do instead.
 *
 * These are plain functions over [ScheduledMessage] so the rules can be read and tested without a
 * phone, an alarm or a live session. [ScheduledMessageManager] does the waking and the sending.
 */
object ScheduledSendPolicy {

    /**
     * How many times one message may be attempted before it is left failed for good. The first
     * attempt is one of them, so four retries follow a first failure.
     */
    const val MAX_ATTEMPTS = 5

    /**
     * The gap before each retry: half a minute, two minutes, ten minutes, half an hour, an hour.
     * A connection that dropped for a moment is caught by the first, and a session that stays down
     * is not hammered while it recovers.
     */
    private val BACKOFF_MS = longArrayOf(30_000L, 120_000L, 600_000L, 1_800_000L, 3_600_000L)

    /** How long to wait before the attempt after [attempt] failures (1 = first retry). */
    fun backoffMs(attempt: Int): Long {
        if (attempt <= 0) return BACKOFF_MS.first()
        return BACKOFF_MS[(attempt - 1).coerceAtMost(BACKOFF_MS.lastIndex)]
    }

    /** True when this message should be attempted now. */
    fun isDue(item: ScheduledMessage, nowMs: Long): Boolean =
        item.status == ScheduledStatus.PENDING && item.scheduledEpochMs <= nowMs

    /** The messages waiting to go out now, oldest first, so they leave in the order they were set. */
    fun dueMessages(messages: List<ScheduledMessage>, nowMs: Long): List<ScheduledMessage> =
        messages.filter { isDue(it, nowMs) }.sortedBy { it.scheduledEpochMs }

    /**
     * After the message went out: a one-time message is done, and a repeating one moves to its next
     * time with a clean attempt count.
     */
    fun afterSuccess(item: ScheduledMessage, nowMs: Long): ScheduledMessage {
        val next = if (item.repeatType == ScheduledRepeatType.ONCE) {
            null
        } else {
            computeNextTriggerEpoch(item.scheduledEpochMs, item.repeatType, item.customDaysOfWeek, nowMs)
        }
        return if (next == null) {
            item.copy(
                status = ScheduledStatus.SENT,
                lastTriggeredAtMs = nowMs,
                retryCount = 0,
                failureReason = null
            )
        } else {
            item.copy(
                status = ScheduledStatus.PENDING,
                scheduledEpochMs = next,
                lastTriggeredAtMs = nowMs,
                retryCount = 0,
                failureReason = null
            )
        }
    }

    /**
     * After a send that did not go through. The message waits for another attempt with a growing
     * gap and keeps the reason it last failed for, so the list can say what is happening. Once the
     * attempts are spent it is failed for good, still carrying that reason, and never goes out
     * quietly later.
     */
    fun afterFailure(item: ScheduledMessage, nowMs: Long, reason: String): ScheduledMessage {
        val attempt = item.retryCount + 1
        if (attempt >= MAX_ATTEMPTS) {
            return item.copy(
                status = ScheduledStatus.FAILED,
                retryCount = attempt,
                lastTriggeredAtMs = nowMs,
                failureReason = reason
            )
        }
        return item.copy(
            status = ScheduledStatus.PENDING,
            retryCount = attempt,
            scheduledEpochMs = nowMs + backoffMs(attempt),
            lastTriggeredAtMs = nowMs,
            failureReason = reason
        )
    }

    /** Cancelling drops the message from the queue, so nothing is left waiting to fire. */
    fun cancel(messages: List<ScheduledMessage>, id: String): List<ScheduledMessage> =
        messages.filterNot { it.id == id }
}
