package com.wa.beastclient.domain.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every engine ML Kit hands out holds a downloaded model in native memory. The cache has to stay
 * small and has to say which engines it dropped, so the caller can close them.
 */
class TranslatorCacheTest {

    @Test
    fun `it keeps the newest pairs and hands back the ones it drops`() {
        val cache = TranslatorCache<String>(2)

        assertTrue(cache.put("ar>en", "first").isEmpty())
        assertTrue(cache.put("en>ar", "second").isEmpty())

        assertEquals(listOf("first"), cache.put("fr>en", "third"))
        assertEquals(2, cache.size())
        assertNull("the oldest pair is gone", cache.get("ar>en"))
        assertEquals("third", cache.get("fr>en"))
    }

    @Test
    fun `reading a pair keeps it`() {
        val cache = TranslatorCache<String>(2)
        cache.put("ar>en", "first")
        cache.put("en>ar", "second")

        cache.get("ar>en")

        assertEquals(listOf("second"), cache.put("fr>en", "third"))
    }

    @Test
    fun `clearing hands everything back`() {
        val cache = TranslatorCache<String>(3)
        cache.put("ar>en", "first")
        cache.put("en>ar", "second")

        assertEquals(listOf("first", "second"), cache.clear())
        assertEquals(0, cache.size())
    }
}
