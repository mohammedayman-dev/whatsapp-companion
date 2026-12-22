package com.wa.beastclient.data.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiSearchIndexTest {

    @Test
    fun aSingleWordFindsEveryEmojiThatMeansIt() {
        val hearts = searchEmoji("heart")
        assertTrue(hearts.contains("❤️"))
        assertTrue(hearts.contains("💔"))
        assertTrue(hearts.contains("🖤"))
    }

    @Test
    fun everyWordHasToMatch() {
        val both = searchEmoji("happy face")
        assertTrue(both.contains("😀"))
        // "happy" alone is not enough for an emoji whose keywords never mention a face.
        assertTrue(searchEmoji("happy").size >= both.size)
        assertEquals(emptyList<String>(), searchEmoji("happy cactus"))
    }

    @Test
    fun theQueryIsTrimmedAndCaseDoesNotMatter() {
        assertEquals(searchEmoji("cat"), searchEmoji("  CAT  "))
    }

    @Test
    fun anEmptyQueryFindsNothingInsteadOfEverything() {
        assertEquals(emptyList<String>(), searchEmoji(""))
        assertEquals(emptyList<String>(), searchEmoji("   "))
    }

    @Test
    fun aWordNobodyUsesFindsNothing() {
        assertEquals(emptyList<String>(), searchEmoji("qwertyuiop"))
    }

    @Test
    fun resultsAreCappedSoATinyQueryCannotBuildAHugeGrid() {
        assertTrue(searchEmoji("a", limit = 5).size <= 5)
    }
}
