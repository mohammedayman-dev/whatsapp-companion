package com.wa.beastclient.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.wa.beastclient.domain.accounts.AccountManager
import java.io.File

@Database(
    entities = [
        ChatEntity::class,
        MessageEntity::class,
        MessageFtsEntity::class,
        MessageEditEntity::class,
        StatusEntity::class,
        PresenceLogEntity::class,
        ProfileHistoryEntity::class,
        PrivacyRuleEntity::class,
        GroupReceiptEntity::class,
        ContactEntity::class,
        MessageReactionEntity::class,
        PollEntity::class,
        PollVoteEntity::class,
        ContactUsernameEntity::class,
        OutboxEntity::class
    ],
    version = 21,
    exportSchema = true
)
abstract class WaUiDatabase : RoomDatabase() {
    abstract fun waDao(): WaDao

    companion object {
        /** Kept in step with @Database(version = 21); the downgrade check reads it by hand. */
        private const val SCHEMA_VERSION = 21

        @Volatile
        private var INSTANCE: WaUiDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chats ADD COLUMN is_community_parent INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chats ADD COLUMN parent_group_jid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE chats ADD COLUMN is_default_subgroup INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `contacts` (
                        `jid` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `about_text` TEXT NOT NULL DEFAULT '',
                        `avatar_path` TEXT,
                        `is_saved` INTEGER NOT NULL DEFAULT 0,
                        `updated_at` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`jid`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chats ADD COLUMN is_locked INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chats ADD COLUMN local_archive_override INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `message_reactions` (`message_id` TEXT NOT NULL, " +
                        "`actor` TEXT NOT NULL, `emoji` TEXT NOT NULL, `updated_at` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`message_id`, `actor`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_message_reactions_message_id` " +
                        "ON `message_reactions` (`message_id`)"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN is_pinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN pinned_until INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN pinned_at INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_messages_chat_jid_is_pinned` " +
                        "ON `messages` (`chat_jid`, `is_pinned`)"
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chats ADD COLUMN last_message_sender_name TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "UPDATE chats SET last_message_sender_name = COALESCE(" +
                        "(SELECT CASE " +
                            "WHEN sender_name != '' THEN sender_name " +
                            "WHEN sender_jid != '' AND instr(sender_jid, '@') > 1 THEN substr(sender_jid, 1, instr(sender_jid, '@') - 1) " +
                            "ELSE '' " +
                        "END " +
                        "FROM messages " +
                        "WHERE messages.chat_jid = chats.jid " +
                            "AND messages.is_from_me = 0 " +
                        "ORDER BY timestamp DESC, rowid DESC LIMIT 1), " +
                        "''" +
                    ") WHERE is_group = 1"
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE statuses ADD COLUMN is_viewed INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN delivered_at INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN read_at INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN played_at INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_sender_jid` ON `messages` (`sender_jid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_quoted_sender` ON `messages` (`quoted_sender`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_message_reactions_actor` ON `message_reactions` (`actor`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_statuses_sender_jid` ON `statuses` (`sender_jid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_group_receipts_participant_jid` ON `group_receipts` (`participant_jid`)")
            }
        }

        internal val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN link_url TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE messages ADD COLUMN link_title TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE messages ADD COLUMN link_description TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE messages ADD COLUMN link_thumb_path TEXT NOT NULL DEFAULT ''")
            }
        }

        internal val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN media_width INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN media_height INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN has_hd_copy INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Polls (#443) and contact usernames (#98). */
        internal val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `polls` (`message_id` TEXT NOT NULL, `chat_jid` TEXT NOT NULL, " +
                        "`options_json` TEXT NOT NULL, `selectable_count` INTEGER NOT NULL, PRIMARY KEY(`message_id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `poll_votes` (`poll_id` TEXT NOT NULL, `voter` TEXT NOT NULL, " +
                        "`voter_jid` TEXT NOT NULL, `options_json` TEXT NOT NULL, `updated_at` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`poll_id`, `voter`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_poll_votes_poll_id` ON `poll_votes` (`poll_id`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `contact_usernames` (`jid` TEXT NOT NULL, `username` TEXT NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL, PRIMARY KEY(`jid`))"
                )
            }
        }

        /** Type of the replied-to message, for the reply bar's icon and label (#481). */
        internal val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN quoted_type TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Messages sent with no connection, kept until they go out. */
        internal val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `outbox` (`message_id` TEXT NOT NULL, `chat_jid` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, `payload_json` TEXT NOT NULL, `created_at` INTEGER NOT NULL, " +
                        "`attempts` INTEGER NOT NULL DEFAULT 0, `last_error` TEXT NOT NULL DEFAULT '', " +
                        "PRIMARY KEY(`message_id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_outbox_created_at` ON `outbox` (`created_at`)")
            }
        }

        /** Business messages with buttons, lists and cards keep what they show here. */
        internal val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN interactive_json TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Forwarded label: whether a message was forwarded and how many times. */
        internal val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN is_forwarded INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN forwarding_score INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN album_parent_id TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Starred messages: a flag the person sets from the message menu. */
        internal val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN is_starred INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Existing rows keep no sender id: the old row never stored one, and making one up
                // would put a name on the wrong member.
                db.execSQL("ALTER TABLE chats ADD COLUMN last_message_sender_jid TEXT NOT NULL DEFAULT ''")
            }
        }

        internal val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Old chats keep the app's sound and avatar: empty means "nothing chosen".
                db.execSQL("ALTER TABLE chats ADD COLUMN custom_notification_sound TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE chats ADD COLUMN custom_avatar_path TEXT NOT NULL DEFAULT ''")
            }
        }

        /** The schema version this build was compiled against. */
        fun buildSchemaVersion(): Int = SCHEMA_VERSION

        /**
         * The version on disk when it is newer than this build, otherwise null. Cheap enough to
         * call before the database is opened: it reads one integer out of the file header.
         */
        fun downgradeBlock(context: Context): Int? {
            AccountManager.init(context)
            val stored = storedVersionOf(AccountManager.roomDatabaseFile(context))
            return if (stored > SCHEMA_VERSION) stored else null
        }

        /** The schema version already on disk, or 0 when there is no file yet. */
        private fun storedVersionOf(databaseFile: File): Int {
            if (!databaseFile.exists()) return 0
            return runCatching {
                android.database.sqlite.SQLiteDatabase.openDatabase(
                    databaseFile.absolutePath,
                    null,
                    android.database.sqlite.SQLiteDatabase.OPEN_READONLY
                ).use { it.version }
            }.getOrDefault(0)
        }

        fun getInstance(context: Context): WaUiDatabase {
            AccountManager.init(context)
            // A restore staged by the chat backup screen lands here, before Room opens the file.
            if (INSTANCE == null) {
                runCatching { com.wa.beastclient.domain.backup.ChatBackupManager.applyPendingRestore(context.applicationContext) }
            }
            return INSTANCE ?: synchronized(this) {
                val databaseFile = AccountManager.roomDatabaseFile(context)
                val storedVersion = storedVersionOf(databaseFile)
                if (storedVersion > SCHEMA_VERSION) {
                    // Downgrade: the file on this phone was written by a newer build. Losing chats
                    // to a downgrade is worse than a build that refuses to start, and the person
                    // who downgraded is the person who can install the newer build again. So the
                    // file is left untouched: never opened, never deleted, never recreated. The
                    // app shows the blocking screen instead (DowngradeBlockingScreen). Do not add
                    // a destructive fallback here for any reason; a forward upgrade with a missing
                    // migration still throws and names the migration it wanted.
                    throw IllegalStateException(
                        "refusing to open a database written by a newer build " +
                            "(on disk $storedVersion, this build $SCHEMA_VERSION)"
                    )
                }
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WaUiDatabase::class.java,
                    databaseFile.absolutePath
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                        MIGRATION_16_17,
                        MIGRATION_17_18,
                        MIGRATION_18_19,
                        MIGRATION_19_20,
                        MIGRATION_20_21
                    )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .addCallback(object : Callback() {
                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            runCatching { db.query("PRAGMA busy_timeout = 10000;").use { it.moveToFirst() } }
                            runCatching { db.query("PRAGMA synchronous = NORMAL;").use { it.moveToFirst() } }
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun closeAndResetInstance() {
            synchronized(this) {
                runCatching { INSTANCE?.close() }
                INSTANCE = null
            }
        }
    }
}
