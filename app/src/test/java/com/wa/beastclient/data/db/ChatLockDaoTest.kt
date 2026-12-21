package com.wa.beastclient.data.db

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The per-chat lock flag on disk.
 *
 * A locked chat is hidden behind the secret code and asks for device authentication when it is
 * opened. The flag lives in the `chats` table, and the risk is that some other write to that row
 * quietly clears it: the chat then looks unlocked and the user never finds out.
 *
 * A history sync is the dangerous one. WhatsApp has no idea Wupp locked a chat, so its snapshot
 * arrives unlocked, and it must not undo the user's choice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ChatLockDaoTest {

    private lateinit var db: WaUiDatabase
    private lateinit var dao: WaDao

    private val ali = "111@s.whatsapp.net"
    private val sara = "222@s.whatsapp.net"
    private val family = "120363000000000000@g.us"

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), WaUiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.waDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `a chat starts unlocked`() = runBlocking {
        dao.upsertChat(ChatEntity(jid = ali, name = "Ali"))

        assertFalse(dao.getChat(ali)!!.isLocked)
    }

    @Test
    fun `locking and unlocking a chat is written to the database`() = runBlocking {
        dao.upsertChat(ChatEntity(jid = ali, name = "Ali"))

        dao.updateChatLock(ali, true)
        assertTrue(dao.getChat(ali)!!.isLocked)

        dao.updateChatLock(ali, false)
        assertFalse(dao.getChat(ali)!!.isLocked)
    }

    @Test
    fun `locking one chat leaves the other chats alone`() = runBlocking {
        dao.upsertChat(ChatEntity(jid = ali, name = "Ali"))
        dao.upsertChat(ChatEntity(jid = sara, name = "Sara"))

        dao.updateChatLock(ali, true)

        assertTrue(dao.getChat(ali)!!.isLocked)
        assertFalse(dao.getChat(sara)!!.isLocked)
    }

    @Test
    fun `locking a chat that is not stored yet does nothing`() = runBlocking {
        dao.updateChatLock("missing@s.whatsapp.net", true)

        assertNull(dao.getChat("missing@s.whatsapp.net"))
    }

    @Test
    fun `a history sync does not unlock a chat the user locked`() = runBlocking {
        dao.upsertChat(ChatEntity(jid = ali, name = "Ali"))
        dao.updateChatLock(ali, true)

        // The snapshot from WhatsApp arrives without the local lock flag.
        dao.insertHistorySyncBatch(
            chats = listOf(
                ChatEntity(jid = ali, name = "Ali (synced)", lastMessageTimestamp = 5_000L)
            ),
            messages = emptyList()
        )

        val chat = dao.getChat(ali)!!
        assertTrue("the local lock must survive a history sync", chat.isLocked)
        // The rest of the snapshot still landed, so the merge really ran.
        assertEquals("Ali (synced)", chat.name)
        assertEquals(5_000L, chat.lastMessageTimestamp)
    }

    @Test
    fun `a chat locked on another phone arrives locked`() = runBlocking {
        dao.insertHistorySyncBatch(
            chats = listOf(ChatEntity(jid = family, name = "Family", isGroup = true, isLocked = true)),
            messages = emptyList()
        )

        assertTrue(dao.getChat(family)!!.isLocked)
    }

    @Test
    fun `an unlocked chat stays unlocked after a history sync`() = runBlocking {
        dao.upsertChat(ChatEntity(jid = ali, name = "Ali"))

        dao.insertHistorySyncBatch(
            chats = listOf(ChatEntity(jid = ali, name = "Ali", lastMessageTimestamp = 7_000L)),
            messages = emptyList()
        )

        assertFalse(dao.getChat(ali)!!.isLocked)
    }
}
