package com.wa.beastclient.domain.translate

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The on-disk translation cache.
 *
 * Every translation is paid for once per device (an ML Kit model run), so the cache is what stops
 * the same sentence being translated again after a restart. These tests drive the real cache code
 * against real SharedPreferences and check three things that break quietly: the text survives a
 * restart, the file never grows past its cap, and the same sentence in two languages stays apart.
 *
 * The translator itself (ML Kit) is not called here: these tests cover the cache and the guards
 * around it, and an empty message never reaches the network-free model download.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MessageTranslationCacheTest {

    private val manager = MessageTranslationManager
    private lateinit var prefs: SharedPreferences

    /** Mirrors MessageTranslationManager.MAX_CACHE_ENTRIES. */
    private val cacheCap = 400

    @Before
    fun setUp() {
        val context: Context = RuntimeEnvironment.getApplication()
        // The manager is a process-wide object, so point it at this test's own preference file
        // and start from an empty cache, exactly like a fresh install.
        prefs = context.getSharedPreferences("wupp_translate_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        field("prefs").set(manager, prefs)
        memoryCache().clear()
        translations().value = emptyMap()
        manager.clearError()
    }

    private fun field(name: String) = MessageTranslationManager::class.java
        .getDeclaredField(name)
        .apply { isAccessible = true }

    @Suppress("UNCHECKED_CAST")
    private fun memoryCache(): LinkedHashMap<String, String> =
        field("memoryCache").get(manager) as LinkedHashMap<String, String>

    @Suppress("UNCHECKED_CAST")
    private fun translations(): MutableStateFlow<Map<String, String>> =
        field("_translations").get(manager) as MutableStateFlow<Map<String, String>>

    private fun putCache(text: String, target: String, translated: String) {
        MessageTranslationManager::class.java
            .getDeclaredMethod(
                "putCache",
                String::class.java,
                String::class.java,
                String::class.java
            )
            .apply { isAccessible = true }
            .invoke(manager, text, target, translated)
    }

    private fun cachedTranslation(text: String, target: String): String? =
        MessageTranslationManager::class.java
            .getDeclaredMethod("cachedTranslation", String::class.java, String::class.java)
            .apply { isAccessible = true }
            .invoke(manager, text, target) as String?

    private fun readCacheFromDisk() {
        MessageTranslationManager::class.java
            .getDeclaredMethod("readCache")
            .apply { isAccessible = true }
            .invoke(manager)
    }

    private fun storedEntries(): List<String> {
        val stored = prefs.getString("translate_cache", null) ?: return emptyList()
        if (stored.isBlank()) return emptyList()
        return stored.split('\u001F')
    }

    @Test
    fun `an empty message is not translated`() = runBlocking {
        assertNull(manager.translateMessage("m1", ""))
        assertNull(manager.translateMessage("m2", "   \n\t "))
        assertTrue(manager.translations.value.isEmpty())
        assertFalse(manager.busy.value)
        assertNull(manager.error.value)
    }

    @Test
    fun `a translation is still there after a restart`() {
        putCache("hello there", "ar", "مرحبا")

        // A restart: the in-memory cache is gone and the saved one is read back.
        memoryCache().clear()
        assertEquals(1, storedEntries().size)
        readCacheFromDisk()

        assertEquals("مرحبا", cachedTranslation("hello there", "ar"))
    }

    @Test
    fun `the cache keeps the newest entries and drops the oldest`() {
        repeat(cacheCap + 25) { index -> putCache("text-$index", "ar", "t-$index") }

        assertEquals(cacheCap, memoryCache().size)
        assertNull("the oldest entries are trimmed first", cachedTranslation("text-0", "ar"))
        assertNull(cachedTranslation("text-24", "ar"))
        assertEquals("t-25", cachedTranslation("text-25", "ar"))
        assertEquals("t-${cacheCap + 24}", cachedTranslation("text-${cacheCap + 24}", "ar"))
        // What is written to disk is the trimmed map, so the file cannot grow without bound.
        assertEquals(cacheCap, storedEntries().size)
    }

    @Test
    fun `the same text in two languages is kept apart`() {
        putCache("hello", "ar", "مرحبا")
        putCache("hello", "fr", "bonjour")

        assertEquals("مرحبا", cachedTranslation("hello", "ar"))
        assertEquals("bonjour", cachedTranslation("hello", "fr"))
    }

    @Test
    fun `whitespace and case are part of the cache key`() {
        putCache("hello", "ar", "مرحبا")

        assertNull(cachedTranslation("hello ", "ar"))
        assertNull(cachedTranslation("Hello", "ar"))
        assertNull(cachedTranslation("hello", "de"))
    }

    @Test
    fun `the chosen target language is remembered`() {
        assertFalse(manager.hasChosenTargetLanguage())

        manager.setTargetLanguage("ar")

        assertTrue(manager.hasChosenTargetLanguage())
        assertEquals("ar", manager.targetLanguage())
        assertEquals("ar", prefs.getString("translate_target_language", null))
    }

    @Test
    fun `hiding one translation leaves the other messages alone`() {
        translations().value = mapOf("m1" to "one", "m2" to "two")

        manager.hideTranslation("m1")

        assertEquals(mapOf("m2" to "two"), manager.translations.value)

        manager.hideAllTranslations()

        assertTrue(manager.translations.value.isEmpty())
    }

    @Test
    fun `an empty saved cache is ignored instead of crashing`() {
        prefs.edit().putString("translate_cache", "").commit()

        readCacheFromDisk()

        assertTrue(memoryCache().isEmpty())
    }

    @Test
    fun `a half written cache entry is skipped`() {
        // A killed process can leave a key with no value behind.
        prefs.edit().putString("translate_cache", "key-without-value\u001Fa\u001Eb").commit()

        readCacheFromDisk()

        assertNull(cachedTranslation("a", "ar"))
        assertEquals(1, memoryCache().size)
        assertEquals("b", memoryCache().values.first())
    }
}
