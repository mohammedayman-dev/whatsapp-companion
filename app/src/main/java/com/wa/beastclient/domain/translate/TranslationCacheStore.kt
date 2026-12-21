package com.wa.beastclient.domain.translate

import android.content.SharedPreferences
import java.security.MessageDigest

/**
 * The translation cache: what stops the same sentence being paid for twice.
 *
 * Every entry costs one on-device model run, so this survives restarts. Entries are keyed by the
 * SHA-256 of target language plus source text, so the same sentence in two languages stays apart
 * and a long message cannot blow up the preference file with its own text.
 *
 * Writes are coalesced. A conversation translates forty messages in a burst, and serialising the
 * whole cache forty times would be pure waste, so [put] hands a flush to the scheduler and the
 * caller decides when it actually lands. With no scheduler it flushes immediately, which is what
 * tests want.
 */
internal class TranslationCacheStore(
    private val prefs: SharedPreferences?,
    private val maxEntries: Int = MAX_ENTRIES,
    private val scheduleFlush: ((() -> Unit) -> Unit)? = null
) {

    private val entries = LinkedHashMap<String, String>()

    /** Number of cached translations held in memory. */
    val size: Int get() = entries.size

    /** Reads what a previous run left behind. */
    fun load() {
        val stored = prefs?.getString(KEY_CACHE, null) ?: return
        if (stored.isBlank()) return
        stored.split(ENTRY_SEPARATOR).forEach { entry ->
            val parts = entry.split(FIELD_SEPARATOR)
            if (parts.size == 2 && parts[0].isNotBlank()) entries[parts[0]] = parts[1]
        }
    }

    /** The translation already known for this text, or null. */
    fun get(text: String, target: String): String? = entries[key(text, target)]

    /** Remembers a translation, trimming the oldest entries when the cache is full. */
    fun put(text: String, target: String, translated: String) {
        entries[key(text, target)] = translated
        while (entries.size > maxEntries) {
            val oldest = entries.keys.firstOrNull() ?: break
            entries.remove(oldest)
        }
        val flush = { flushNow() }
        if (scheduleFlush != null) scheduleFlush.invoke(flush) else flushNow()
    }

    /** Writes the cache to disk now. Safe to call when nothing changed. */
    fun flushNow() {
        val preferences = prefs ?: return
        val stored = buildString {
            entries.entries.forEachIndexed { index, entry ->
                if (index > 0) append(ENTRY_SEPARATOR)
                append(entry.key).append(FIELD_SEPARATOR).append(entry.value)
            }
        }
        preferences.edit().putString(KEY_CACHE, stored).apply()
    }

    /** The cache key for one message in one language: 64 hex characters, always. */
    fun key(text: String, target: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$target|$text".toByteArray())
        val out = CharArray(digest.size * 2)
        var i = 0
        for (byte in digest) {
            val value = byte.toInt() and 0xFF
            out[i++] = HEX_DIGITS[value ushr 4]
            out[i++] = HEX_DIGITS[value and 0x0F]
        }
        return String(out)
    }

    private companion object {
        const val MAX_ENTRIES = 400
        const val KEY_CACHE = "translate_cache"
        const val ENTRY_SEPARATOR = '\u001F'
        const val FIELD_SEPARATOR = '\u001E'
        val HEX_DIGITS = "0123456789abcdef".toCharArray()
    }
}
