package com.wa.beastclient.domain.storage

import com.wa.beastclient.data.db.MessageMediaRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The storage screen's per-chat numbers have to match what clearing a chat really frees, or the
 * user deletes the wrong things and the space does not come back.
 */
class ChatMediaUsageTest {

    private val groupA = "120363000000000001@g.us"
    private val groupB = "120363000000000002@g.us"
    private val status = "status@broadcast"

    private fun ref(
        id: String,
        chatJid: String,
        path: String,
        viewOnce: Boolean = false,
        deleted: Boolean = false
    ) = MessageMediaRef(
        id = id,
        chatJid = chatJid,
        localMediaPath = path,
        isViewOnce = viewOnce,
        isDeletedBySender = deleted
    )

    private fun sizes(vararg pairs: Pair<String, Long>): (String) -> Long {
        val map = pairs.toMap()
        return { path -> map[path] ?: 0L }
    }

    @Test
    fun `each chat gets the bytes of the files only it holds`() {
        val refs = listOf(
            ref("m1", groupA, "/m/a1.jpg"),
            ref("m2", groupA, "/m/a2.mp4"),
            ref("m3", groupB, "/m/b1.jpg")
        )
        val usage = mediaUsageByChat(refs, sizes("/m/a1.jpg" to 100, "/m/a2.mp4" to 900, "/m/b1.jpg" to 50))

        assertEquals(2, usage.size)
        assertEquals(groupA, usage[0].chatJid)
        assertEquals(1000, usage[0].bytes)
        assertEquals(2, usage[0].fileCount)
        assertEquals(groupB, usage[1].chatJid)
        assertEquals(50, usage[1].bytes)
    }

    @Test
    fun `a file two chats point at is promised to neither`() {
        // Deleting it for one chat would break the other message, so the cleanup plan keeps it.
        val refs = listOf(
            ref("m1", groupA, "/m/shared.jpg"),
            ref("m2", groupB, "/m/shared.jpg"),
            ref("m3", groupA, "/m/own.jpg")
        )
        val usage = mediaUsageByChat(refs, sizes("/m/shared.jpg" to 500, "/m/own.jpg" to 20))

        val a = usage.first { it.chatJid == groupA }
        assertEquals(20, a.bytes)
        assertEquals(1, a.fileCount)
        assertTrue("chat B only holds the shared file", usage.none { it.chatJid == groupB })
    }

    @Test
    fun `view once and deleted-for-everyone media is not counted`() {
        val refs = listOf(
            ref("m1", groupA, "/m/once.jpg", viewOnce = true),
            ref("m2", groupA, "/m/gone.jpg", deleted = true),
            ref("m3", groupA, "/m/keep.jpg")
        )
        val usage = mediaUsageByChat(refs, sizes("/m/once.jpg" to 400, "/m/gone.jpg" to 400, "/m/keep.jpg" to 10))

        assertEquals(1, usage.size)
        assertEquals(10, usage[0].bytes)
    }

    @Test
    fun `statuses are left out`() {
        val refs = listOf(
            ref("m1", status, "/m/status.jpg"),
            ref("m2", groupA, "/m/a.jpg")
        )
        val usage = mediaUsageByChat(refs, sizes("/m/status.jpg" to 700, "/m/a.jpg" to 5))

        assertEquals(listOf(groupA), usage.map { it.chatJid })
    }

    @Test
    fun `a chat with nothing left to clear is not listed`() {
        val refs = listOf(ref("m1", groupA, "/m/once.jpg", viewOnce = true))

        assertTrue(mediaUsageByChat(refs, sizes("/m/once.jpg" to 400)).isEmpty())
    }
}
