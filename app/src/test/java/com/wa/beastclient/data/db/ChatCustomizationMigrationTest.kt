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
 * A chat can carry its own notification sound and its own picture. A chat that existed before the
 * columns did must come out with both empty, which means "use the app's", never a guess.
 *
 * The exported schema stops at 19, so this starts there and runs both steps: 19 to 20 (the last
 * message's sender id) and 20 to 21 (these two columns).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ChatCustomizationMigrationTest {

    private val schemaDir = File("schemas/com.wa.beastclient.data.db.WaUiDatabase")
    private val groupJid = "120363000000000001@g.us"

    @Test
    fun migrationTo21AddsTheSoundAndThePictureAndLeavesOldChatsEmpty() {
        val context = RuntimeEnvironment.getApplication()
        val dbFile = context.getDatabasePath("migration_20_21.db")
        dbFile.parentFile?.mkdirs()
        dbFile.delete()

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

        val room = Room.databaseBuilder(context, WaUiDatabase::class.java, dbFile.absolutePath)
            .addMigrations(WaUiDatabase.MIGRATION_19_20, WaUiDatabase.MIGRATION_20_21)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = room.waDao()
            runBlocking {
                val old = dao.getChat(groupJid)!!
                assertEquals("an old chat has no sound of its own", "", old.customNotificationSound)
                assertEquals("an old chat has no picture of its own", "", old.customAvatarPath)

                dao.upsertChat(
                    old.copy(
                        customNotificationSound = "content://media/internal/audio/media/42",
                        customAvatarPath = "/data/user/0/com.mohammed.wuppbuild/files/chat_avatar_1.jpg"
                    )
                )
                val saved = dao.getChat(groupJid)!!
                assertEquals("content://media/internal/audio/media/42", saved.customNotificationSound)
                assertEquals("/data/user/0/com.mohammed.wuppbuild/files/chat_avatar_1.jpg", saved.customAvatarPath)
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
