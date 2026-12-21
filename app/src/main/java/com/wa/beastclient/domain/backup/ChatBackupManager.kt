package com.wa.beastclient.domain.backup

import android.content.Context
import android.net.Uri
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.domain.accounts.AccountManager
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

    private val MAGIC = "WUPPCHATBAK".toByteArray(Charsets.US_ASCII) // 11 bytes
    private const val VERSION: Byte = 1
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val CHUNK_BYTES = 1 shl 20
    private const val ITERATIONS = 210_000
    private const val KEY_BITS = 256

    private const val DB_NAME = "wa_ui.db"
    private const val PENDING_MARKER = "restore.pending"
    private const val STAGING_DIR = "chat-restore"

    const val MIN_PASSPHRASE_LENGTH = 8

    data class BackupResult(val bytes: Long, val files: Int, val includedMedia: Boolean)
    data class RestoreResult(val files: Int)

    class BackupException(message: String) : IOException(message)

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
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(passphrase, salt)

        counting.write(MAGIC)
        counting.write(byteArrayOf(VERSION))
        counting.write(byteArrayOf(SALT_BYTES.toByte()))
        counting.write(salt)

        val cipherStream = ChunkedGcmOutputStream(counting, key)
        var written = 0
        ZipOutputStream(cipherStream).use { zip ->
            files.forEachIndexed { index, (relative, file) ->
                onProgress("Backing up ${index + 1} of ${files.size}: $relative")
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
            val header = ByteArray(MAGIC.size + 1 + 1 + SALT_BYTES)
            readFully(input, header)
            if (!header.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
                throw BackupException("That file is not a Wupp chat backup")
            }
            if (header[MAGIC.size] != VERSION) throw BackupException("This backup needs a newer version of Wupp")
            val saltLength = header[MAGIC.size + 1].toInt() and 0xFF
            if (saltLength != SALT_BYTES) throw BackupException("That backup is damaged")
            val salt = header.copyOfRange(MAGIC.size + 2, header.size)
            val key = deriveKey(passphrase, salt)

            var count = 0
            ZipInputStream(ChunkedGcmInputStream(input, key), Charsets.UTF_8).use { zip ->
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

    private fun deriveKey(passphrase: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase, salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun collectFiles(dataDir: File, includeMedia: Boolean): List<Pair<String, File>> {
        val out = ArrayList<Pair<String, File>>()
        val skipNames = setOf(PENDING_MARKER)
        val mediaRoots = setOf("media", "vault", "stickers", "models")
        fun walk(dir: File, prefix: String) {
            val children = dir.listFiles() ?: return
            for (child in children) {
                val name = child.name
                if (name in skipNames) continue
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

    private fun readFully(input: InputStream, buffer: ByteArray) {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read <= 0) throw BackupException("That file is too short to be a chat backup")
            offset += read
        }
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

    /** Encrypts plaintext in fixed-size chunks, each with its own nonce and GCM tag. */
    private class ChunkedGcmOutputStream(
        private val out: OutputStream,
        private val key: SecretKeySpec
    ) : OutputStream() {
        private val buffer = ByteArray(CHUNK_BYTES)
        private var filled = 0
        private val random = SecureRandom()
        private val lengthBytes = ByteArray(4)
        private var closed = false

        override fun write(b: Int) {
            if (filled == buffer.size) flushChunk()
            buffer[filled++] = b.toByte()
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            var offset = off
            var remaining = len
            while (remaining > 0) {
                val room = buffer.size - filled
                val take = if (remaining < room) remaining else room
                System.arraycopy(b, offset, buffer, filled, take)
                filled += take
                offset += take
                remaining -= take
                if (filled == buffer.size) flushChunk()
            }
        }

        private fun flushChunk() {
            if (filled == 0) return
            val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            val body = cipher.doFinal(buffer, 0, filled)
            val payload = iv + body
            writeInt(out, payload.size)
            out.write(payload)
            filled = 0
        }

        override fun flush() {
            flushChunk()
            out.flush()
        }

        override fun close() {
            if (closed) return
            closed = true
            flushChunk()
            writeInt(out, 0)
            out.flush()
            out.close()
        }
    }

    /** Reads the chunked stream written by [ChunkedGcmOutputStream]. */
    private class ChunkedGcmInputStream(
        private val input: InputStream,
        private val key: SecretKeySpec
    ) : InputStream() {
        private var chunk = ByteArray(0)
        private var position = 0
        private var finished = false

        override fun read(): Int {
            if (!ensureChunk()) return -1
            return chunk[position++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!ensureChunk()) return -1
            val take = minOf(len, chunk.size - position)
            System.arraycopy(chunk, position, b, off, take)
            position += take
            return take
        }

        private fun ensureChunk(): Boolean {
            if (position < chunk.size) return true
            if (finished) return false
            val length = readInt(input)
            if (length == 0) {
                finished = true
                return false
            }
            if (length < IV_BYTES + TAG_BITS / 8) throw BackupException("That backup is damaged")
            val payload = ByteArray(length)
            readFully(input, payload)
            val iv = payload.copyOfRange(0, IV_BYTES)
            val body = payload.copyOfRange(IV_BYTES, payload.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            chunk = try {
                cipher.doFinal(body)
            } catch (e: Exception) {
                throw BackupException("Wrong passphrase, or the file is damaged")
            }
            position = 0
            return true
        }
    }

    private fun writeInt(out: OutputStream, value: Int) {
        out.write(byteArrayOf(
            (value ushr 24 and 0xFF).toByte(),
            (value ushr 16 and 0xFF).toByte(),
            (value ushr 8 and 0xFF).toByte(),
            (value and 0xFF).toByte()
        ))
    }

    private fun readInt(input: InputStream): Int {
        val bytes = ByteArray(4)
        readFully(input, bytes)
        return ((bytes[0].toInt() and 0xFF) shl 24) or
            ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or
            (bytes[3].toInt() and 0xFF)
    }
}
