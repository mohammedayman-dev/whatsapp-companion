package com.wa.beastclient.domain.storage

import com.wa.beastclient.data.db.MessageMediaRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The storage screen's by-type numbers have to match what clearing a type really frees, or the
 * user clears photos expecting space and nothing changes.
 */
class MediaKindUsageTest {

    private fun ref(id: String, chat: String, path: String, type: String) = MessageMediaRef(
        id = id,
        chatJid = chat,
        localMediaPath = path,
        isViewOnce = false,
        isDeletedBySender = false,
        msgType = type
    )

    private fun sizes(vararg pairs: Pair<String, Long>): (String) -> Long {
        val map = pairs.toMap()
        return { path -> map[path] ?: 0L }
    }

    @Test
    fun `message types map to the kinds the user picks`() {
        assertEquals(MediaKind.PHOTO, mediaKindOf("IMAGE"))
        assertEquals(MediaKind.PHOTO, mediaKindOf("GIF"))
        assertEquals(MediaKind.VIDEO, mediaKindOf("VIDEO"))
        assertEquals(MediaKind.VOICE, mediaKindOf("PTT"))
        assertEquals(MediaKind.AUDIO, mediaKindOf("AUDIO"))
        assertEquals(MediaKind.DOCUMENT, mediaKindOf("DOCUMENT"))
        assertEquals(MediaKind.STICKER, mediaKindOf("STICKER"))
        assertEquals(MediaKind.OTHER, mediaKindOf("LOCATION"))
        assertEquals("type from WhatsApp is not always upper case", MediaKind.PHOTO, mediaKindOf("image"))
    }

    @Test
    fun `each kind gets the bytes of its own files, biggest first`() {
        val refs = listOf(
            ref("m1", "a@g.us", "/m/1.jpg", "IMAGE"),
            ref("m2", "a@g.us", "/m/2.mp4", "VIDEO"),
            ref("m3", "b@g.us", "/m/3.jpg", "IMAGE"),
            ref("m4", "b@g.us", "/m/4.ogg", "PTT")
        )
        val usage = mediaUsageByKind(
            refs,
            sizes("/m/1.jpg" to 100, "/m/2.mp4" to 900, "/m/3.jpg" to 40, "/m/4.ogg" to 60)
        )

        assertEquals(MediaKind.VIDEO, usage[0].kind)
        assertEquals(900, usage[0].bytes)
        assertEquals(MediaKind.PHOTO, usage[1].kind)
        assertEquals(140, usage[1].bytes)
        assertEquals(2, usage[1].fileCount)
        assertEquals(MediaKind.VOICE, usage[2].kind)
        assertEquals(60, usage[2].bytes)
        assertEquals(3, usage.size)
    }

    @Test
    fun `a file two kinds both point at is promised to neither`() {
        val refs = listOf(
            ref("m1", "a@g.us", "/m/shared.bin", "IMAGE"),
            ref("m2", "a@g.us", "/m/shared.bin", "DOCUMENT")
        )
        val usage = mediaUsageByKind(refs, sizes("/m/shared.bin" to 500))

        assertTrue("nothing can be freed without breaking the other message", usage.isEmpty())
    }

    @Test
    fun `an empty phone has no kinds to show`() {
        assertTrue(mediaUsageByKind(emptyList(), sizes()).isEmpty())
    }
}
