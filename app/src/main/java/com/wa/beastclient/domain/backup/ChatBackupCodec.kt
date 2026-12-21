package com.wa.beastclient.domain.backup

import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The encryption under the chat backup, with nothing Android in it.
 *
 * AES-256-GCM in 1 MB chunks, keyed by PBKDF2-HMAC-SHA256 from the user's passphrase. Each chunk
 * carries its own nonce and tag, so a truncated or tampered file fails at the chunk that is wrong
 * instead of decrypting halfway. The header is
 * `[11-byte magic][1-byte version][1-byte salt length][16-byte salt]`, then
 * `[4-byte length][ciphertext + 16-byte tag]` per chunk, closed by a zero length.
 *
 * This lives apart from [ChatBackupManager] so the format can be tested without a phone.
 */
object ChatBackupCodec {

    private val MAGIC = "WUPPCHATBAK".toByteArray(Charsets.US_ASCII) // 11 bytes
    private const val VERSION: Byte = 1
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val CHUNK_BYTES = 1 shl 20
    private const val ITERATIONS = 210_000
    private const val KEY_BITS = 256

    class BackupException(message: String) : IOException(message)

    /**
     * Writes the header to [out] and returns a stream that encrypts everything written to it.
     * Closing the returned stream closes [out].
     */
    fun encryptingStream(out: OutputStream, passphrase: CharArray): OutputStream {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        out.write(MAGIC)
        out.write(byteArrayOf(VERSION))
        out.write(byteArrayOf(SALT_BYTES.toByte()))
        out.write(salt)
        return ChunkedGcmOutputStream(out, deriveKey(passphrase, salt))
    }

    /**
     * Reads the header from [input] and returns a stream that decrypts what follows.
     * Throws [BackupException] when the file is not a backup, uses another format version, or was
     * written with a different passphrase.
     */
    fun decryptingStream(input: InputStream, passphrase: CharArray): InputStream {
        val header = ByteArray(MAGIC.size + 2 + SALT_BYTES)
        readFully(input, header)
        if (!header.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            throw BackupException("That file is not a Wupp chat backup")
        }
        if (header[MAGIC.size] != VERSION) {
            throw BackupException("This backup needs a newer version of Wupp")
        }
        val saltLength = header[MAGIC.size + 1].toInt() and 0xFF
        if (saltLength != SALT_BYTES) throw BackupException("That backup is damaged")
        val salt = header.copyOfRange(MAGIC.size + 2, header.size)
        return ChunkedGcmInputStream(input, deriveKey(passphrase, salt))
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase, salt, ITERATIONS, KEY_BITS)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun readFully(input: InputStream, buffer: ByteArray) {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read <= 0) throw BackupException("That file is too short to be a chat backup")
            offset += read
        }
    }

    private fun writeInt(out: OutputStream, value: Int) {
        out.write(
            byteArrayOf(
                (value ushr 24 and 0xFF).toByte(),
                (value ushr 16 and 0xFF).toByte(),
                (value ushr 8 and 0xFF).toByte(),
                (value and 0xFF).toByte()
            )
        )
    }

    private fun readInt(input: InputStream): Int {
        val bytes = ByteArray(4)
        readFully(input, bytes)
        return ((bytes[0].toInt() and 0xFF) shl 24) or
            ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or
            (bytes[3].toInt() and 0xFF)
    }

    /** Encrypts plaintext in fixed-size chunks, each with its own nonce and GCM tag. */
    private class ChunkedGcmOutputStream(
        out: OutputStream,
        private val key: SecretKeySpec
    ) : FilterOutputStream(out) {
        private val buffer = ByteArray(CHUNK_BYTES)
        private var filled = 0
        private val random = SecureRandom()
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
        input: InputStream,
        private val key: SecretKeySpec
    ) : FilterInputStream(input) {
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
            val length = readInt(`in`)
            if (length == 0) {
                finished = true
                return false
            }
            if (length < IV_BYTES + TAG_BITS / 8) throw BackupException("That backup is damaged")
            val payload = ByteArray(length)
            readFully(`in`, payload)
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
}
