package com.wa.beastclient.ui.components

import com.wa.beastclient.data.media.CustomStickerItem
import com.wa.beastclient.data.media.CustomStickerStore
import com.wa.beastclient.data.media.StickerPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How Studio stickers are laid out under their pack headers in the sticker dock.
 *
 * What breaks quietly here: a pack drawing a header with nothing under it, a search hiding the
 * stickers of a pack it did not match, and stickers landing under another pack's name.
 */
class StickerPackSectionsTest {

    private val myStickers = StickerPack(CustomStickerStore.DEFAULT_PACK_ID, CustomStickerStore.PACK_NAME, 0L)
    private val cats = StickerPack("pack_cats", "Cats", 1L)
    private val work = StickerPack("pack_work", "Work", 2L)

    private fun sticker(id: String, label: String, packId: String) =
        CustomStickerItem(id = id, label = label, filePath = "/tmp/$id.webp", createdAt = 0L, packId = packId)

    @Test
    fun eachPackKeepsItsOwnStickersUnderItsOwnName() {
        val stickers = listOf(
            sticker("s1", "Studio Sticker", CustomStickerStore.DEFAULT_PACK_ID),
            sticker("s2", "Studio Sticker", cats.id),
            sticker("s3", "Studio Sticker", cats.id)
        )

        val sections = buildStickerPackSections(listOf(myStickers, cats, work), stickers, "")

        assertEquals(2, sections.size)
        assertEquals(CustomStickerStore.PACK_NAME, sections[0].title)
        assertEquals(listOf("s1"), sections[0].stickers.map { it.id })
        assertEquals("Cats", sections[1].title)
        assertEquals(listOf("s2", "s3"), sections[1].stickers.map { it.id })
    }

    @Test
    fun aPackWithNothingInItDrawsNoHeader() {
        val sections = buildStickerPackSections(
            packs = listOf(myStickers, cats, work),
            stickers = listOf(sticker("s1", "Studio Sticker", work.id)),
            query = ""
        )

        assertEquals(1, sections.size)
        assertEquals("Work", sections[0].title)
    }

    @Test
    fun aSearchKeepsOnlyThePacksItMatches() {
        val stickers = listOf(
            sticker("s1", "Happy cat", cats.id),
            sticker("s2", "Office chair", work.id)
        )

        val sections = buildStickerPackSections(listOf(myStickers, cats, work), stickers, "cat")

        assertEquals(1, sections.size)
        assertEquals(cats.id, sections[0].packId)
        assertEquals(listOf("s1"), sections[0].stickers.map { it.id })
    }

    @Test
    fun nothingToShowMeansNoSectionsAtAll() {
        assertTrue(buildStickerPackSections(listOf(myStickers, cats), emptyList(), "").isEmpty())
        assertTrue(
            buildStickerPackSections(
                listOf(myStickers),
                listOf(sticker("s1", "Happy cat", CustomStickerStore.DEFAULT_PACK_ID)),
                "dog"
            ).isEmpty()
        )
    }
}
