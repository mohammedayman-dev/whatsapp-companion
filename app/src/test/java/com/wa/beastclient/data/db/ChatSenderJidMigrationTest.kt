package com.wa.beastclient.data.db

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * The chat row learns who sent its last message, so the list can show the name this phone gave
 * that member. A chat that existed before the column did keeps no sender id: empty means unknown,
 * and the list falls back to WhatsApp's name instead of inventing one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ChatSenderJidMigrationTest {

    private val schemaDir = File("schemas/com.wa.beastclient.data.db.WaUiDatabase")
    private val groupJid = "120363000000000001@g.us"

    @Test
    fun migration19To20AddsTheSenderJidAndLeavesOldRowsUnknown() {
        val context = RuntimeEnvironment.getApplication()
        val dbFile = context.getDatabasePath("migration_19_20.db")
        dbFile.parentFile?.mkdirs()
        dbFile.delete()

        // A version-19 database exactly as Room created it, holding one group chat.
        val v19 = JSONObject(File(schemaDir, "19.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
            createFromSchema(db, v19)
            db.execSQL(
                "INSERT INTO chats (jid, name, about_text, is_group, is_favorite, is_pinned, pin_order, " +
                    "is_muted, mute_end_time, is_archived, unread_count, last_message_preview, " +
                    "last_message_type, last_message_from_me, last_message_status, " +
                    "last_message_is_deleted, last_message_timestamp, has_deleted_messages, " +
                    "has_edited_messages, is_online, last_seen, chat_presence, ephemeral_duration) " +
                    "VALUES ('$groupJid', 'Test group', '', 1, 0, 0, 0, 0, 0, 0, 0, 'hello', 'TEXT', 0, " +
                    "'DELIVERED', 0, 0, 0, 0, 0, 0, '', 0)"
            )
            db.version = 19
        }

        // Room runs the migration, then checks every table against what the app expects.
        val room = Room.databaseBuilder(context, WaUiDatabase::class.java, dbFile.absolutePath)
            .addMigrations(WaUiDatabase.MIGRATION_19_20, WaUiDatabase.MIGRATION_20_21)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = room.waDao()
            runBlocking {
                val old = dao.getChat(groupJid)!!
                assertEquals(
                    "an old chat row must not claim a sender",
                    "",
                    old.lastMessageSenderJid
                )

                // A sender written after the migration survives the round trip.
                dao.upsertChat(old.copy(lastMessageSenderJid = "201111111111@s.whatsapp.net"))
                assertEquals(
                    "201111111111@s.whatsapp.net",
                    dao.getChat(groupJid)!!.lastMessageSenderJid
                )
            }
        } finally {
            room.close()
        }
    }

    private fun createFromSchema(db: SQLiteDatabase, schema: JSONObject) {
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val name = e.getString("tableName")
            db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", name))
            val indices = e.optJSONArray("indices") ?: JSONArray()
            for (j in 0 until indices.length()) {
                db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
            }
            val triggers = e.optJSONArray("contentSyncTriggers") ?: JSONArray()
            for (j in 0 until triggers.length()) db.execSQL(triggers.getString(j))
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
    }
}
