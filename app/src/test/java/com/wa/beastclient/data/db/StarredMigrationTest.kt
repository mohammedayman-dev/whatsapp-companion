package com.wa.beastclient.data.db

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** A starred message remembers its star in a new `is_starred` column, and nothing else moves. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StarredMigrationTest {

    private val schemaDir = File("schemas/com.wa.beastclient.data.db.WaUiDatabase")

    @Test
    fun migration18To19AddsTheStarAndRoomAcceptsTheResult() {
        val context = RuntimeEnvironment.getApplication()
        val dbFile = context.getDatabasePath("migration_18_19.db")
        dbFile.parentFile?.mkdirs()
        dbFile.delete()

        // A version-18 database exactly as Room created it, with one stored message.
        val v18 = JSONObject(File(schemaDir, "18.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
            createFromSchema(db, v18)
            db.execSQL(
                "INSERT INTO messages (id, chat_jid, sender_jid, sender_name, is_from_me, timestamp, body, msg_type, " +
                    "mime_type, file_size, duration_sec, waveform_csv, delivery_status, is_deleted_by_sender, deleted_at, " +
                    "is_edited, edited_at, is_view_once, view_once_state, is_ephemeral, ephemeral_duration, ephemeral_start, " +
                    "mentions_csv, reaction_summary) " +
                    "VALUES ('m1', 'c@s.whatsapp.net', 's@s.whatsapp.net', 'S', 0, 1, 'hello', 'TEXT', " +
                    "'', 0, 0, '', 'DELIVERED', 0, 0, 0, 0, 0, 'NONE', 0, 0, 0, '', '')"
            )
            db.version = 18
        }

        // Room runs the migration, then checks every table against what the app expects.
        val room = Room.databaseBuilder(context, WaUiDatabase::class.java, dbFile.absolutePath)
            .addMigrations(WaUiDatabase.MIGRATION_18_19, WaUiDatabase.MIGRATION_19_20, WaUiDatabase.MIGRATION_20_21)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = room.waDao()
            runBlocking {
                // An older message starts out unstarred.
                assertFalse(dao.getMessage("m1")!!.isStarred)

                // Starring it sticks, and unstarring clears it again.
                dao.setMessageStarred("m1", true)
                assertTrue(dao.getMessage("m1")!!.isStarred)
                dao.setMessageStarred("m1", false)
                assertFalse(dao.getMessage("m1")!!.isStarred)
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
