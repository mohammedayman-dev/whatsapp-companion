package com.wa.beastclient.domain.drafts

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Turns a burst of draft edits into one disk write.
 *
 * Typing a paragraph used to be one write per letter: every keystroke reached
 * [ChatDraftManager.saveDraft] and went straight to SharedPreferences. The in-memory draft still
 * updates on every keystroke, because that is what the composer reads; only the disk write waits.
 * A write is due [delayMs] after the first edit of a burst and always carries the newest text, so
 * nothing typed in the meantime is lost. [flush] writes everything still waiting, which is what
 * closing the app has to do before it is killed.
 */
internal class DraftWriteQueue(
    private val scope: CoroutineScope,
    private val delayMs: Long,
    private val write: (chatJid: String, text: String) -> Unit
) {
    private class Pending(var text: String, var job: Job?)

    private val pending = mutableMapOf<String, Pending>()

    fun schedule(chatJid: String, text: String) {
        synchronized(pending) {
            val entry = pending.getOrPut(chatJid) { Pending(text, null) }
            entry.text = text
            if (entry.job?.isActive == true) return
            entry.job = scope.launch {
                delay(delayMs)
                val latest = synchronized(pending) { pending.remove(chatJid)?.text }
                if (latest != null) write(chatJid, latest)
            }
        }
    }

    fun flush() {
        val waiting = synchronized(pending) {
            val copy = pending.toMap()
            pending.clear()
            copy
        }
        waiting.forEach { (chatJid, entry) ->
            entry.job?.cancel()
            write(chatJid, entry.text)
        }
    }
}
