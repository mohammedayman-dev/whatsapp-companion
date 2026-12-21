package com.wa.beastclient.domain.backup

import android.content.Context
import android.net.Uri
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.domain.accounts.AccountManager
import java.io.File
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The failure type callers already catch; the codec owns the actual class. */
typealias BackupException = ChatBackupCodec.BackupException

/**
 * Encrypted backup of the chat database and the media that belongs to it.
 *
 * The file is a ZIP of the account's data folder, encrypted with AES-256-GCM under a key derived
 * from a passphrase the user types (PBKDF2-HMAC-SHA256). Nothing leaves the phone and no key is
 * stored: without the passphrase the file cannot be opened.
 *
 * Layout: [12-byte magic][1-byte version][16-byte salt][1-byte salt length][chunks...]
 * where each chunk is [4-byte ciphertext length][ciphertext + 16-byte GCM tag] and a zero length
 * closes the stream. Chunking keeps authentication per megabyte so a truncated file fails loudly
 * instead of decrypting halfway.
 */
object ChatBackupManager {

    /** The database file inside the account folder, and the marker that stages a restore. */
    private const val DB_NAME = "wa_ui.db"
    private const val PENDING_MARKER = "restore.pending"
    private const val STAGING_DIR = "chat-restore"

    const val MIN_PASSPHRASE_LENGTH = 8

    data class BackupResult(val bytes: Long, val files: Int, val includedMedia: Boolean)
    data class RestoreResult(val files: Int)

    /** File name suggestion for the "save as" picker. */
    fun suggestedFileName(timestamp: Long): String {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US)
            .format(java.util.Date(timestamp))
        return "wupp-chats-$stamp.wuppbak"
    }

    /**
     * Writes an encrypted backup of the active account to [uri].
     * [includeMedia] adds the media, sticker and vault folders; the database is always included.
     */
    suspend fun createBackup(
        context: Context,
        uri: Uri,
        passphrase: CharArray,
        includeMedia: Boolean,
        onProgress: (String) -> Unit = {}
    ): BackupResult = withContext(Dispatchers.IO) {
        if (passphrase.size < MIN_PASSPHRASE_LENGTH) {
            throw BackupException("Passphrase is too short")
        }
        val dataDir = AccountManager.dataDir(context)
        // Fold the write-ahead log into the database file so the copy is complete on its own.
        runCatching {
            WaUiDatabase.getInstance(context).openHelper.writableDatabase
                .query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        }
        val files = collectFiles(dataDir, includeMedia)
        if (files.none { it.first == DB_NAME }) throw BackupException("Chat database not found")

        val resolver = context.contentResolver
        val raw = resolver.openOutputStream(uri, "wt") ?: throw BackupException("Could not open the chosen file")
        val counting = CountingOutputStream(raw)
        val cipherStream = ChatBackupCodec.encryptingStream(counting, passphrase)
        var written = 0
        ZipOutputStream(cipherStream).use { zip ->
            for ((relative, file) in files) {
                onProgress("Backing up ${written + 1} of ${files.size}: $relative")
                val entry = ZipEntry(relative)
                entry.time = file.lastModified()
                zip.putNextEntry(entry)
                file.inputStream().use { input -> input.copyTo(zip, 64 * 1024) }
                zip.closeEntry()
                written++
            }
        }
        counting.flush()
        BackupResult(bytes = counting.count, files = written, includedMedia = includeMedia)
    }

    /**
     * Decrypts [uri] into a staging folder. Media is copied into place right away; the database is
     * staged and swapped in on the next app start, so the running session is never pulled out from
     * under itself. Returns how many files the archive held.
     */
    suspend fun restoreBackup(
        context: Context,
        uri: Uri,
        passphrase: CharArray,
        onProgress: (String) -> Unit = {}
    ): RestoreResult = withContext(Dispatchers.IO) {
        val dataDir = AccountManager.dataDir(context)
        val staging = File(context.cacheDir, STAGING_DIR)
        staging.deleteRecursively()
        if (!staging.mkdirs()) throw BackupException("Could not prepare storage for the restore")

        val raw = context.contentResolver.openInputStream(uri)
            ?: throw BackupException("Could not open the chosen file")
        raw.use { input ->
            var count = 0
            ZipInputStream(ChatBackupCodec.decryptingStream(input, passphrase), Charsets.UTF_8).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) {
                        zip.closeEntry()
                        continue
                    }
                    val safeName = entry.name.replace('\\', '/').trimStart('/')
                    if (safeName.isEmpty() || safeName.contains("..")) {
                        throw BackupException("That backup contains an unsafe path")
                    }
                    onProgress("Restoring $safeName")
                    if (safeName == DB_NAME) {
                        File(staging, DB_NAME).outputStream().use { out -> zip.copyTo(out, 64 * 1024) }
                    } else {
                        val target = File(dataDir, safeName)
                        target.parentFile?.mkdirs()
                        target.outputStream().use { out -> zip.copyTo(out, 64 * 1024) }
                    }
                    count++
                    zip.closeEntry()
                }
            }
            if (!File(staging, DB_NAME).exists()) throw BackupException("That backup has no chat database")
            File(dataDir, PENDING_MARKER).writeText(STAGING_DIR)
            RestoreResult(files = count)
        }
    }

    /** True when a restore is waiting for the next app start. */
    fun hasPendingRestore(context: Context): Boolean =
        File(AccountManager.dataDir(context), PENDING_MARKER).exists()

    /**
     * Swaps a staged database in. Called before Room opens the database, so it only ever runs at a
     * cold start. Returns true when a restore was applied.
     */
    fun applyPendingRestore(context: Context): Boolean = runCatching {
        val dataDir = AccountManager.dataDir(context)
        val marker = File(dataDir, PENDING_MARKER)
        if (!marker.exists()) return false
        val staged = File(context.cacheDir, STAGING_DIR)
        val stagedDb = File(staged, DB_NAME)
        if (!stagedDb.exists()) {
            marker.delete()
            return false
        }
        val live = AccountManager.roomDatabaseFile(context)
        File(live.path + "-wal").delete()
        File(live.path + "-shm").delete()
        live.delete()
        stagedDb.copyTo(live, overwrite = true)
        stagedDb.delete()
        marker.delete()
        true
    }.getOrDefault(false)

    /**
     * The files to put in the archive, as paths relative to the account folder.
     *
     * The database always goes in. Media folders go in only when the user asked for them, and the
     * write-ahead log, the shared-memory file and the restore marker are always left out: the first
     * two are folded into the database by the checkpoint, and the marker belongs to this phone.
     */
    private fun collectFiles(dataDir: File, includeMedia: Boolean): List<Pair<String, File>> {
        val out = ArrayList<Pair<String, File>>()
        val mediaRoots = setOf("media", "vault", "stickers", "models")
        fun walk(dir: File, prefix: String) {
            val children = dir.listFiles() ?: return
            for (child in children) {
                val name = child.name
                if (name == PENDING_MARKER) continue
                if (name.endsWith("-wal") || name.endsWith("-shm")) continue
                if (name.endsWith(".restore")) continue
                val relative = if (prefix.isEmpty()) name else "$prefix/$name"
                if (child.isDirectory) {
                    if (!includeMedia && prefix.isEmpty() && name in mediaRoots) continue
                    walk(child, relative)
                } else if (child.length() > 0 || name == DB_NAME) {
                    out.add(relative to child)
                }
            }
        }
        walk(dataDir, "")
        return out
    }

    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var count: Long = 0
            private set

        override fun write(b: Int) {
            out.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }
    }

}
