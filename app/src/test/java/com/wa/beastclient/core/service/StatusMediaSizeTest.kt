package com.wa.beastclient.core.service

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The size guard in front of a status post.
 *
 * The engine reads the whole file into memory before it uploads it, so a long video used to take
 * the app down with it. The guard refuses a file that big before anything is read, and the message
 * tells the person what to do. The boundary is a memory limit, well above what WhatsApp accepts,
 * so it never refuses a file that would have posted.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StatusMediaSizeTest {

    private val limit = WaRealtimeService.MAX_STATUS_MEDIA_BYTES

    @Test
    fun anOrdinaryPhotoOrClipIsAllowed() {
        assertFalse(WaRealtimeService.statusMediaTooLarge(12L * 1024 * 1024))
    }

    @Test
    fun aFileExactlyAtTheLimitIsAllowed() {
        assertFalse(WaRealtimeService.statusMediaTooLarge(limit))
    }

    @Test
    fun aFileOneByteOverTheLimitIsRefused() {
        assertTrue(WaRealtimeService.statusMediaTooLarge(limit + 1))
    }

    @Test
    fun anEmptyFileIsNotRefusedForItsSize() {
        assertFalse(WaRealtimeService.statusMediaTooLarge(0L))
    }

    @Test
    fun aSmallHeapLowersTheCeilingSoTheUploadCannotRunThePhoneOutOfMemory() {
        // A 128 MB heap cannot hold a 64 MB file plus its upload copy: a quarter of it is the limit.
        val smallHeap = 128L * 1024 * 1024
        assertEquals(smallHeap / 4, WaRealtimeService.statusMediaLimitBytes(smallHeap))
        assertFalse(WaRealtimeService.statusMediaTooLarge(20L * 1024 * 1024, smallHeap))
        assertTrue(WaRealtimeService.statusMediaTooLarge(40L * 1024 * 1024, smallHeap))
    }

    @Test
    fun aRoomyHeapKeepsTheNormalCeiling() {
        val roomyHeap = 4096L * 1024 * 1024
        assertEquals(WaRealtimeService.MAX_STATUS_MEDIA_BYTES, WaRealtimeService.statusMediaLimitBytes(roomyHeap))
        assertFalse(WaRealtimeService.statusMediaTooLarge(WaRealtimeService.MAX_STATUS_MEDIA_BYTES, roomyHeap))
        assertTrue(WaRealtimeService.statusMediaTooLarge(WaRealtimeService.MAX_STATUS_MEDIA_BYTES + 1, roomyHeap))
    }

    @Test
    fun theLimitIsLargeEnoughToBeAMemoryGuardOnly() {
        // 64 MB: far above any status WhatsApp accepts, so this never becomes a hidden file limit.
        assertTrue(limit >= 64L * 1024 * 1024)
    }
}
