package com.wa.beastclient.data.media

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * Sticker packs, tested through the store's own API over a scratch folder.
 *
 * What breaks quietly here: a sticker losing the pack it was filed under after a restart, a removed
 * pack taking its stickers with it, an old manifest (written before packs existed) coming back empty,
 * and a pack name that ends up blank or doubled in the dock.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CustomStickerStorePackTest {

    private fun scratchDir(tag: String): File {
        val dir = File(RuntimeEnvironment.getApplication().cacheDir, "sticker_packs_${tag}_${System.nanoTime()}")
        dir.mkdirs()
        return dir
    }

    private fun stickerFile(dir: File, name: String): File =
        File(dir, name).apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

    private fun open(dir: File): CustomStickerStore =
        CustomStickerStore.createForTest(RuntimeEnvironment.getApplication(), dir)

    @Test
    fun aStickerKeepsItsPackAcrossARestart() {
        val dir = scratchDir("restart")
        val first = open(dir)
        stickerFile(dir, "studio_1.webp")
        first.refresh()

        val pack = first.createPack("Cats").getOrThrow()
        assertTrue(first.moveSticker("studio_1", pack.id))
        assertEquals(pack.id, first.stickers.value.single().packId)

        val second = open(dir)
        assertEquals(pack.id, second.stickers.value.single().packId)
        assertEquals("Cats", second.packs.value.first { it.id == pack.id }.name)
    }

    @Test
    fun theDefaultPackIsAlwaysThereAndCannotBeRemoved() {
        val dir = scratchDir("default")
        val store = open(dir)

        assertEquals(CustomStickerStore.DEFAULT_PACK_ID, store.packs.value.first().id)
        assertEquals(CustomStickerStore.PACK_NAME, store.packs.value.first().name)
        assertFalse(store.deletePack(CustomStickerStore.DEFAULT_PACK_ID))
        assertFalse(store.renamePack(CustomStickerStore.DEFAULT_PACK_ID, "Something else"))
        assertEquals(CustomStickerStore.PACK_NAME, store.packs.value.first().name)
    }

    @Test
    fun removingAPackKeepsItsStickersAndMovesThemHome() {
        val dir = scratchDir("delete")
        val store = open(dir)
        stickerFile(dir, "studio_1.webp")
        stickerFile(dir, "studio_2.webp")
        store.refresh()

        val pack = store.createPack("Cats").getOrThrow()
        store.moveSticker("studio_1", pack.id)
        store.moveSticker("studio_2", pack.id)
        assertEquals(2, store.stickersInPack(pack.id).size)

        assertTrue(store.deletePack(pack.id))
        assertNull(store.packById(pack.id))
        assertEquals(2, store.stickers.value.size)
        assertTrue(store.stickers.value.all { it.packId == CustomStickerStore.DEFAULT_PACK_ID })
        assertEquals(2, store.stickersInPack(CustomStickerStore.DEFAULT_PACK_ID).size)
        assertTrue(File(dir, "studio_1.webp").exists())

        val restarted = open(dir)
        assertEquals(2, restarted.stickersInPack(CustomStickerStore.DEFAULT_PACK_ID).size)
    }

    @Test
    fun anOldManifestWithoutPacksLoadsIntoTheDefaultPack() {
        val dir = scratchDir("legacy")
        val file = stickerFile(dir, "studio_7.webp")
        File(dir, "manifest.json").writeText(
            """[{"id":"studio_7","label":"Old one","filePath":"${file.absolutePath}","createdAt":7}]"""
        )

        val store = open(dir)
        val sticker = store.stickers.value.single()
        assertEquals("studio_7", sticker.id)
        assertEquals("Old one", sticker.label)
        assertEquals(CustomStickerStore.DEFAULT_PACK_ID, sticker.packId)
        assertEquals(1, store.packs.value.size)
    }

    @Test
    fun aPackNeedsAUsableNameThatIsNotAlreadyTaken() {
        val dir = scratchDir("names")
        val store = open(dir)

        assertTrue(store.createPack("   ").isFailure)
        val pack = store.createPack("  Cats   and dogs ").getOrThrow()
        assertEquals("Cats and dogs", pack.name)
        assertTrue(store.createPack("cats AND dogs").isFailure)
        assertTrue(store.createPack("Dogs").isSuccess)

        assertFalse(store.renamePack(pack.id, "  "))
        assertFalse(store.renamePack(pack.id, "Dogs"))
        assertTrue(store.renamePack(pack.id, "Cats"))
        assertEquals("Cats", store.packById(pack.id)?.name)
    }

    @Test
    fun aStickerCannotMoveIntoAPackThatIsNotThere() {
        val dir = scratchDir("missing")
        val store = open(dir)
        stickerFile(dir, "studio_1.webp")
        store.refresh()

        assertFalse(store.moveSticker("studio_1", "pack_does_not_exist"))
        assertEquals(CustomStickerStore.DEFAULT_PACK_ID, store.stickers.value.single().packId)
        assertFalse(store.moveSticker("nope", CustomStickerStore.DEFAULT_PACK_ID))
    }

    @Test
    fun aStickerWrittenUnderAnUnknownPackFallsBackToTheDefaultOne() {
        val dir = scratchDir("orphan")
        val file = stickerFile(dir, "studio_9.webp")
        File(dir, "manifest.json").writeText(
            """
            {"version":2,"packs":[{"id":"pack_my_stickers","name":"My Stickers","createdAt":0}],
             "stickers":[{"id":"studio_9","label":"Orphan","filePath":"${file.absolutePath}","createdAt":9,"packId":"pack_gone"}]}
            """.trimIndent()
        )

        val store = open(dir)
        val sticker = store.stickers.value.single()
        assertEquals(CustomStickerStore.DEFAULT_PACK_ID, sticker.packId)
        assertNotNull(store.packById(CustomStickerStore.DEFAULT_PACK_ID))
    }
}
