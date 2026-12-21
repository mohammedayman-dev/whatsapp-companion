package com.wa.beastclient.domain.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The chat backup format is the one place where a mistake loses the user's messages, so the codec
 * is tested on the JVM without a phone: a round trip, a wrong passphrase, a truncated file and a
 * flipped byte all have to behave.
 */
class ChatBackupCodecTest {

    private val passphrase = "correct horse battery".toCharArray()

    private fun encrypt(payload: ByteArray, passphrase: CharArray = this.passphrase): ByteArray {
        val out = ByteArrayOutputStream()
        ChatBackupCodec.encryptingStream(out, passphrase).use { it.write(payload) }
        return out.toByteArray()
    }

    private fun decrypt(blob: ByteArray, passphrase: CharArray = this.passphrase): ByteArray {
        val input = ByteArrayInputStream(blob)
        return ChatBackupCodec.decryptingStream(input, passphrase).use { it.readBytes() }
    }

    @Test
    fun roundTripAcrossChunkBoundary() {
        // Larger than one 1 MB chunk, so the chunk loop and the closing zero-length marker both run.
        val payload = ByteArray(2 * 1024 * 1024 + 12345)
        Random(7).nextBytes(payload)

        assertArrayEquals(payload, decrypt(encrypt(payload)))
    }

    @Test
    fun roundTripOfEmptyPayload() {
        assertEquals(0, decrypt(encrypt(ByteArray(0))).size)
    }

    @Test
    fun wrongPassphraseIsRejected() {
        val blob = encrypt("hello there".toByteArray())
        try {
            decrypt(blob, "not the passphrase".toCharArray())
            fail("a wrong passphrase must not decrypt")
        } catch (e: ChatBackupCodec.BackupException) {
            assertTrue(e.message!!.contains("passphrase", ignoreCase = true))
        }
    }

    @Test
    fun truncatedFileIsRejected() {
        val blob = encrypt(ByteArray(64 * 1024) { it.toByte() })
        val truncated = blob.copyOfRange(0, blob.size - 40)
        try {
            decrypt(truncated)
            fail("a truncated backup must not decrypt")
        } catch (e: ChatBackupCodec.BackupException) {
            // Either the header or the last chunk fails; both are loud.
        }
    }

    @Test
    fun flippedByteIsRejected() {
        val blob = encrypt(ByteArray(64 * 1024) { it.toByte() })
        // Flip a byte inside the ciphertext, past the header.
        blob[blob.size / 2] = (blob[blob.size / 2].toInt() xor 0x01).toByte()
        try {
            decrypt(blob)
            fail("a tampered backup must not decrypt")
        } catch (e: ChatBackupCodec.BackupException) {
            // expected
        }
    }

    @Test
    fun foreignFileIsRejectedBeforeAnyKeyWork() {
        val notABackup = ByteArray(200) { 0x41 }
        try {
            decrypt(notABackup)
            fail("a file that is not a backup must be refused")
        } catch (e: ChatBackupCodec.BackupException) {
            assertTrue(e.message!!.contains("not a Wupp chat backup"))
        }
    }

    @Test
    fun twoBackupsOfTheSameTextDiffer() {
        // A fresh salt and nonce per file: the same chats must not produce the same bytes.
        val payload = "same message".toByteArray()
        val first = encrypt(payload)
        val second = encrypt(payload)
        assertTrue("encryption must not be deterministic", !first.contentEquals(second))
    }
}
