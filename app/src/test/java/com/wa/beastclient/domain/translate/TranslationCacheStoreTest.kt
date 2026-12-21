package com.wa.beastclient.domain.translate

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The translation cache, tested through its own API instead of the manager's internals.
 *
 * What breaks quietly here is persistence (the cache silently stops surviving a restart), the cap
 * (the file grows without bound), and key collisions (two languages sharing one entry).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TranslationCacheStoreTest {

    private lateinit var prefs: SharedPreferences

    @Before
    fun setUp() {
        val context: Context = RuntimeEnvironment.getApplication()
        prefs = context.getSharedPreferences("translate_cache_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    @Test
    fun aTranslationSurvivesARestart() {
        val first = TranslationCacheStore(prefs)
        first.put("hello", "ar", "مرحبا")
        first.flushNow()

        val second = TranslationCacheStore(prefs)
        second.load()

        assertEquals("مرحبا", second.get("hello", "ar"))
    }

    @Test
    fun theSameSentenceInTwoLanguagesStaysApart() {
        val store = TranslationCacheStore(prefs)
        store.put("hello", "ar", "مرحبا")
        store.put("hello", "fr", "bonjour")

        assertEquals("مرحبا", store.get("hello", "ar"))
        assertEquals("bonjour", store.get("hello", "fr"))
        assertNotEquals(store.key("hello", "ar"), store.key("hello", "fr"))
    }

    @Test
    fun theCacheStopsAtItsCapAndDropsTheOldest() {
        val store = TranslationCacheStore(prefs, maxEntries = 10)
        repeat(25) { index -> store.put("message $index", "ar", "traduction $index") }

        assertEquals(10, store.size)
        assertNull("the oldest entries are the ones dropped", store.get("message 0", "ar"))
        assertEquals("traduction 24", store.get("message 24", "ar"))
    }

    @Test
    fun writesAreCoalescedUntilTheScheduledFlushRuns() {
        var pending: (() -> Unit)? = null
        var scheduled = 0
        val store = TranslationCacheStore(prefs, scheduleFlush = { flush ->
            scheduled++
            pending = flush
        })

        store.put("one", "ar", "واحد")
        store.put("two", "ar", "اثنان")
        assertEquals("the store must not write on every put", "", prefs.getString("translate_cache", "") ?: "")
        assertEquals(2, scheduled)

        pending?.invoke()

        val reloaded = TranslationCacheStore(prefs)
        reloaded.load()
        assertEquals("واحد", reloaded.get("one", "ar"))
        assertEquals("اثنان", reloaded.get("two", "ar"))
    }

    @Test
    fun aKeyIsAlwaysSixtyFourHexCharacters() {
        val store = TranslationCacheStore(prefs)
        val key = store.key("a very long message ".repeat(200), "ar")
        assertEquals(64, key.length)
        assertTrue(key.all { it in "0123456789abcdef" })
        assertEquals("the same text must always key the same", key, store.key("a very long message ".repeat(200), "ar"))
    }
}
