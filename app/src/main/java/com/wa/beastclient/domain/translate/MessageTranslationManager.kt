package com.wa.beastclient.domain.translate

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * On-device message translation.
 *
 * Everything happens on the phone through ML Kit: no message text leaves the device, and there is
 * no API key or account behind it. The first use of a language pair downloads that language model,
 * which the UI asks about first; after that the model is local and works offline.
 *
 * Translations are keyed by message id so the chat can draw them inline, and the same source text
 * in the same target language is never translated twice: a small on-disk cache keeps the last few
 * hundred results and is trimmed oldest-first.
 */
object MessageTranslationManager {
    private const val PREFS = "wupp_translate_prefs"
    private const val KEY_TARGET_LANGUAGE = "translate_target_language"
    private const val KEY_CACHE = "translate_cache"
    private const val MAX_CACHE_ENTRIES = 400
    /** Writes to disk are coalesced: a whole conversation translates in one burst, not 40 writes. */
    private const val CACHE_FLUSH_DELAY_MS = 2_000L

    private lateinit var prefs: SharedPreferences
    private val translators = mutableMapOf<String, Translator>()
    private val memoryCache = LinkedHashMap<String, String>()
    private val flushHandler = Handler(Looper.getMainLooper())
    @Volatile private var flushScheduled = false
    private val flushRunnable = Runnable { flushCacheNow() }
    private val hexDigits = "0123456789abcdef".toCharArray()

    private val _translations = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Message id to translated text, for the messages translated in this session. */
    val translations: StateFlow<Map<String, String>> = _translations.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        synchronized(this) {
            if (::prefs.isInitialized) return
            prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            readCache()
        }
    }

    /** The language translations are shown in; the phone's own language until the user picks one. */
    fun targetLanguage(): String {
        val saved = if (::prefs.isInitialized) prefs.getString(KEY_TARGET_LANGUAGE, null) else null
        return saved?.takeIf { it.isNotBlank() } ?: deviceLanguage()
    }

    fun hasChosenTargetLanguage(): Boolean =
        ::prefs.isInitialized && !prefs.getString(KEY_TARGET_LANGUAGE, null).isNullOrBlank()

    fun setTargetLanguage(languageCode: String) {
        if (!::prefs.isInitialized) return
        prefs.edit().putString(KEY_TARGET_LANGUAGE, languageCode).apply()
    }

    fun clearError() {
        _error.value = null
    }

    /** Drops the inline translation for one message, leaving the cache alone. */
    fun hideTranslation(messageId: String) {
        _translations.value = _translations.value - messageId
    }

    fun hideAllTranslations() {
        _translations.value = emptyMap()
    }

    /**
     * Translates one message and publishes it under [messageId]. Returns the text, or null when the
     * message has nothing to translate.
     */
    suspend fun translateMessage(messageId: String, text: String): String? {
        val source = text.trim()
        if (source.isEmpty()) return null
        val target = targetLanguage()
        val cached = cachedTranslation(source, target)
        if (cached != null) {
            _translations.value = _translations.value + (messageId to cached)
            return cached
        }
        _busy.value = true
        _error.value = null
        return try {
            val translator = translatorFor(target)
            val translated = translator.translateText(source)
            putCache(source, target, translated)
            _translations.value = _translations.value + (messageId to translated)
            translated
        } catch (t: Throwable) {
            _error.value = t.message ?: "Translation failed"
            null
        } finally {
            _busy.value = false
        }
    }

    /** Translates a whole conversation in order, skipping messages that are already showing. */
    suspend fun translateConversation(messages: List<Pair<String, String>>) {
        if (messages.isEmpty()) return
        _busy.value = true
        _error.value = null
        try {
            val target = targetLanguage()
            val translator = translatorFor(target)
            for ((id, body) in messages) {
                if (_translations.value.containsKey(id)) continue
                val source = body.trim()
                if (source.isEmpty()) continue
                val cached = cachedTranslation(source, target)
                if (cached != null) {
                    _translations.value = _translations.value + (id to cached)
                    continue
                }
                runCatching { translator.translateText(source) }
                    .onSuccess { translated ->
                        putCache(source, target, translated)
                        _translations.value = _translations.value + (id to translated)
                    }
            }
        } catch (t: Throwable) {
            _error.value = t.message ?: "Translation failed"
        } finally {
            _busy.value = false
        }
    }

    private fun translatorFor(target: String): Translator = synchronized(translators) {
        translators.getOrPut(target) {
            val source = sourceLanguageFor(target)
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(source)
                    .setTargetLanguage(target)
                    .build()
            )
        }
    }

    private suspend fun Translator.translateText(text: String): String {
        // The model is fetched the first time this language pair is used; ML Kit keeps it locally.
        suspendCancellableCoroutine<Unit> { cont ->
            downloadModelIfNeeded(DownloadConditions.Builder().build())
                .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
        }
        return suspendCancellableCoroutine { cont ->
            translate(text)
                .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
        }
    }

    /** ML Kit needs an explicit source language; the phone's own language is the best guess. */
    private fun sourceLanguageFor(target: String): String {
        val device = deviceLanguage()
        return if (device == target) TranslateLanguage.ENGLISH else device
    }

    private fun deviceLanguage(): String {
        val tag = Locale.getDefault().language
        return TranslateLanguage.fromLanguageTag(tag) ?: TranslateLanguage.ENGLISH
    }

    private fun cacheKey(text: String, target: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$target|$text".toByteArray())
        // Hand-rolled hex: the old "%02x".format() ran 32 formatter calls for every lookup, which
        // is the hot path while a conversation translates.
        val out = CharArray(digest.size * 2)
        var i = 0
        for (byte in digest) {
            val value = byte.toInt() and 0xFF
            out[i++] = hexDigits[value ushr 4]
            out[i++] = hexDigits[value and 0x0F]
        }
        return String(out)
    }

    private fun cachedTranslation(text: String, target: String): String? {
        val key = cacheKey(text, target)
        return memoryCache[key]
    }

    private fun putCache(text: String, target: String, translated: String) {
        val key = cacheKey(text, target)
        memoryCache[key] = translated
        while (memoryCache.size > MAX_CACHE_ENTRIES) {
            val oldest = memoryCache.keys.firstOrNull() ?: break
            memoryCache.remove(oldest)
        }
        scheduleCacheFlush()
    }

    /** Coalesces cache writes: one disk write per burst instead of one per translated message. */
    private fun scheduleCacheFlush() {
        if (!::prefs.isInitialized || flushScheduled) return
        flushScheduled = true
        flushHandler.postDelayed(flushRunnable, CACHE_FLUSH_DELAY_MS)
    }

    private fun flushCacheNow() {
        flushScheduled = false
        if (!::prefs.isInitialized) return
        val stored = buildString {
            memoryCache.entries.forEachIndexed { index, entry ->
                if (index > 0) append('\u001F')
                append(entry.key).append('\u001E').append(entry.value)
            }
        }
        prefs.edit().putString(KEY_CACHE, stored).apply()
    }

    private fun readCache() {
        val stored = prefs.getString(KEY_CACHE, null) ?: return
        if (stored.isBlank()) return
        stored.split('\u001F').forEach { entry ->
            val parts = entry.split('\u001E')
            if (parts.size == 2 && parts[0].isNotBlank()) {
                memoryCache[parts[0]] = parts[1]
            }
        }
    }
}
