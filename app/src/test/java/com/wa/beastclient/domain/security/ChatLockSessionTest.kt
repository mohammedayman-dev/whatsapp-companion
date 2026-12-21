package com.wa.beastclient.domain.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Which locked chats have been opened with device authentication in this session.
 *
 * The session is what lets one chat ask for the fingerprint while the rest of the app stays open.
 * Getting it wrong is a privacy bug in one direction (a locked chat opens without asking) or a
 * usability bug in the other (a chat keeps asking every time you go back to it).
 */
class ChatLockSessionTest {

    private val ali = "111@s.whatsapp.net"
    private val sara = "222@s.whatsapp.net"

    @Before
    fun clear() {
        ChatLockSession.lockAll()
    }

    @Test
    fun `nothing is unlocked until the device says so`() {
        assertFalse(ChatLockSession.isUnlocked(ali))
        assertTrue(ChatLockSession.unlockedChatJids.value.isEmpty())
    }

    @Test
    fun `unlocking one chat leaves every other chat locked`() {
        ChatLockSession.markUnlocked(ali)

        assertTrue(ChatLockSession.isUnlocked(ali))
        assertFalse(ChatLockSession.isUnlocked(sara))
        assertEquals(setOf(ali), ChatLockSession.unlockedChatJids.value)
    }

    @Test
    fun `unlocking the same chat twice keeps one entry`() {
        ChatLockSession.markUnlocked(ali)
        ChatLockSession.markUnlocked(ali)

        assertEquals(setOf(ali), ChatLockSession.unlockedChatJids.value)
    }

    @Test
    fun `locking one chat keeps the others open`() {
        ChatLockSession.markUnlocked(ali)
        ChatLockSession.markUnlocked(sara)

        ChatLockSession.lock(ali)

        assertFalse(ChatLockSession.isUnlocked(ali))
        assertTrue(ChatLockSession.isUnlocked(sara))
    }

    @Test
    fun `locking a chat that was never unlocked changes nothing`() {
        ChatLockSession.markUnlocked(ali)

        ChatLockSession.lock(sara)

        assertEquals(setOf(ali), ChatLockSession.unlockedChatJids.value)
    }

    @Test
    fun `lock all closes every chat that was open`() {
        ChatLockSession.markUnlocked(ali)
        ChatLockSession.markUnlocked(sara)

        ChatLockSession.lockAll()

        assertTrue(ChatLockSession.unlockedChatJids.value.isEmpty())
        assertFalse(ChatLockSession.isUnlocked(ali))
        assertFalse(ChatLockSession.isUnlocked(sara))
    }
}
