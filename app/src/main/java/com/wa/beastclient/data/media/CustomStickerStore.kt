package com.wa.beastclient.data.media

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/** A local-only pack of Studio stickers. Packs never leave the phone. */
data class StickerPack(
    val id: String,
    val name: String,
    val createdAt: Long
)

data class CustomStickerItem(
    val id: String,
    val label: String,
    val filePath: String,
    val createdAt: Long,
    val packId: String = CustomStickerStore.DEFAULT_PACK_ID
)

/** What `manifest.json` holds: the packs the user made plus the stickers filed under them. */
internal data class StickerManifest(
    val packs: List<StickerPack>,
    val stickers: List<CustomStickerItem>
)

/**
 * A pack name as the store keeps it: trimmed, single-spaced and capped, or null when nothing usable
 * is left. A blank name is never a pack, so the caller gets null instead of an empty header.
 */
internal fun normalizeStickerPackName(raw: String): String? {
    val cleaned = raw.trim().replace(Regex("\\s+"), " ")
    if (cleaned.isEmpty()) return null
    return cleaned.take(MAX_STICKER_PACK_NAME)
}

/**
 * Which pack a sticker really belongs to. A sticker written before packs existed, or one whose pack
 * was removed on another install, falls back to the default pack instead of disappearing.
 */
internal fun resolveStickerPackId(raw: String?, knownPackIds: Set<String>): String {
    val clean = raw?.trim().orEmpty()
    return if (clean.isNotEmpty() && clean in knownPackIds) clean else CustomStickerStore.DEFAULT_PACK_ID
}

/** Stickers of a removed pack move to the destination pack; their files are left alone. */
internal fun reassignStickersToPack(
    stickers: List<CustomStickerItem>,
    fromPackId: String,
    toPackId: String
): List<CustomStickerItem> = stickers.map { item ->
    if (item.packId == fromPackId) item.copy(packId = toPackId) else item
}

/**
 * Reads either manifest shape: the v1 bare array of stickers (no packs at all) or the v2 object
 * holding `packs` and `stickers`. Anything unreadable becomes an empty manifest, never a crash:
 * a broken file must not cost the user the stickers still sitting on disk.
 */
internal fun parseStickerManifest(raw: String?): StickerManifest {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return StickerManifest(emptyList(), emptyList())
    if (!text.startsWith("{")) {
        val legacy = runCatching { JSONArray(text) }.getOrNull() ?: return StickerManifest(emptyList(), emptyList())
        return StickerManifest(emptyList(), parseStickerArray(legacy))
    }
    val root = runCatching { JSONObject(text) }.getOrNull() ?: return StickerManifest(emptyList(), emptyList())
    val packs = buildList {
        val arr = root.optJSONArray("packs") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            if (id.isEmpty()) continue
            add(
                StickerPack(
                    id = id,
                    name = normalizeStickerPackName(obj.optString("name")) ?: id,
                    createdAt = obj.optLong("createdAt", 0L)
                )
            )
        }
    }
    return StickerManifest(packs, parseStickerArray(root.optJSONArray("stickers") ?: JSONArray()))
}

private fun parseStickerArray(arr: JSONArray): List<CustomStickerItem> = buildList {
    for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val id = obj.optString("id").trim()
        val path = obj.optString("filePath").trim()
        if (id.isEmpty() || path.isEmpty()) continue
        add(
            CustomStickerItem(
                id = id,
                label = obj.optString("label", "My Sticker"),
                filePath = path,
                createdAt = obj.optLong("createdAt", 0L),
                packId = obj.optString("packId").trim()
            )
        )
    }
}

internal fun encodeStickerManifest(
    packs: List<StickerPack>,
    stickers: List<CustomStickerItem>
): String {
    val root = JSONObject()
    root.put("version", 2)
    val packArr = JSONArray()
    packs.forEach { pack ->
        packArr.put(
            JSONObject().apply {
                put("id", pack.id)
                put("name", pack.name)
                put("createdAt", pack.createdAt)
            }
        )
    }
    root.put("packs", packArr)
    val stickerArr = JSONArray()
    stickers.forEach { item ->
        stickerArr.put(
            JSONObject().apply {
                put("id", item.id)
                put("label", item.label)
                put("filePath", item.filePath)
                put("createdAt", item.createdAt)
                put("packId", item.packId)
            }
        )
    }
    root.put("stickers", stickerArr)
    return root.toString()
}

/**
 * Local-only store for stickers created in Wupp Sticker Studio.
 * Encodes 512x512 WebP assets with transparency and stores metadata locally with zero network traffic.
 *
 * Stickers are filed under packs. The default pack ("My Stickers") always exists, keeps its name and
 * cannot be removed, so every sticker has somewhere to live and the dock always has one header it can
 * rely on. Removing a pack moves its stickers back to the default pack instead of deleting them.
 */
class CustomStickerStore private constructor(
    private val appContext: Context,
    private val rootOverride: File? = null
) {
    private val stickersDir: File
        get() = rootOverride ?: EagerMediaVault.customStickersDir(appContext)
    private val manifestFile: File
        get() = File(stickersDir, "manifest.json")

    private val _packs = MutableStateFlow(defaultPackOnly())
    val packs: StateFlow<List<StickerPack>> = _packs.asStateFlow()

    private val _stickers = MutableStateFlow<List<CustomStickerItem>>(emptyList())
    val stickers: StateFlow<List<CustomStickerItem>> = _stickers.asStateFlow()

    init {
        refresh()
    }

    fun reloadForActiveAccount() {
        refresh()
    }

    fun refresh() {
        val raw = if (manifestFile.exists()) {
            runCatching { manifestFile.readText() }.getOrNull()
        } else {
            null
        }
        val manifest = parseStickerManifest(raw)
        val packs = mergeWithDefaultPack(manifest.packs)
        val knownIds = packs.mapTo(HashSet()) { it.id }
        val loaded = manifest.stickers
            .map { it.copy(packId = resolveStickerPackId(it.packId, knownIds)) }
            .filter { File(it.filePath).let { f -> f.exists() && f.length() > 0L } }
        val knownPaths = loaded.mapTo(HashSet()) { it.filePath }
        val discovered = stickersDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("webp", ignoreCase = true) && !knownPaths.contains(it.absolutePath) }
            ?.map { f ->
                CustomStickerItem(
                    id = f.nameWithoutExtension,
                    label = "Studio Sticker",
                    filePath = f.absolutePath,
                    createdAt = f.lastModified(),
                    packId = DEFAULT_PACK_ID
                )
            }
            .orEmpty()
        val merged = (loaded + discovered).sortedByDescending { it.createdAt }
        _packs.value = packs
        _stickers.value = merged
    }

    /** The stickers of one pack, newest first, the way the dock draws a pack. */
    fun stickersInPack(packId: String): List<CustomStickerItem> {
        val resolved = resolveStickerPackId(packId, _packs.value.mapTo(HashSet()) { it.id })
        return _stickers.value.filter { it.packId == resolved }
    }

    fun packById(packId: String): StickerPack? = _packs.value.firstOrNull { it.id == packId }

    fun saveStickerBitmap(
        bitmap: Bitmap,
        label: String = "My Sticker",
        packId: String = DEFAULT_PACK_ID
    ): Result<CustomStickerItem> =
        runCatching {
            val dir = stickersDir
            if (!dir.exists()) dir.mkdirs()
            val scaled = if (bitmap.width == 512 && bitmap.height == 512) {
                bitmap
            } else {
                Bitmap.createScaledBitmap(bitmap, 512, 512, true)
            }
            val now = System.currentTimeMillis()
            val id = "studio_$now"
            val outFile = File(dir, "$id.webp")
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            FileOutputStream(outFile).use { out ->
                scaled.compress(format, 90, out)
            }
            if (scaled !== bitmap) scaled.recycle()

            val targetPack = resolveStickerPackId(packId, _packs.value.mapTo(HashSet()) { it.id })
            val item = CustomStickerItem(
                id = id,
                label = label.trim().ifBlank { "My Sticker" }.take(32),
                filePath = outFile.absolutePath,
                createdAt = now,
                packId = targetPack
            )
            val updated = listOf(item) + _stickers.value.filterNot { it.id == id }
            persist(_packs.value, updated)
            _stickers.value = updated
            item
        }

    fun deleteSticker(id: String): Boolean {
        val target = _stickers.value.firstOrNull { it.id == id } ?: return false
        runCatching { File(target.filePath).delete() }
        val updated = _stickers.value.filterNot { it.id == id }
        persist(_packs.value, updated)
        _stickers.value = updated
        return true
    }

    /**
     * Makes a new empty pack. The name has to be usable and not already taken, otherwise the caller
     * gets a failure it can show instead of a second pack with the same header.
     */
    fun createPack(name: String): Result<StickerPack> = runCatching {
        val clean = normalizeStickerPackName(name)
            ?: throw IllegalArgumentException("A pack needs a name")
        val current = _packs.value
        if (current.any { it.name.equals(clean, ignoreCase = true) }) {
            throw IllegalArgumentException("A pack called \"$clean\" already exists")
        }
        val now = System.currentTimeMillis()
        val pack = StickerPack(id = newPackId(current.mapTo(HashSet()) { it.id }, now), name = clean, createdAt = now)
        val next = mergeWithDefaultPack(current + pack)
        persist(next, _stickers.value)
        _packs.value = next
        pack
    }

    fun renamePack(id: String, name: String): Boolean {
        if (id == DEFAULT_PACK_ID) return false
        val current = _packs.value
        val target = current.firstOrNull { it.id == id } ?: return false
        val clean = normalizeStickerPackName(name) ?: return false
        if (clean == target.name) return true
        if (current.any { it.id != id && it.name.equals(clean, ignoreCase = true) }) return false
        val next = current.map { if (it.id == id) it.copy(name = clean) else it }
        persist(next, _stickers.value)
        _packs.value = next
        return true
    }

    /**
     * Removes a pack and keeps its stickers: they move to the default pack. The default pack itself
     * cannot be removed, and neither can a pack that is not there.
     */
    fun deletePack(id: String): Boolean {
        if (id == DEFAULT_PACK_ID) return false
        val current = _packs.value
        if (current.none { it.id == id }) return false
        val nextPacks = current.filterNot { it.id == id }
        val nextStickers = reassignStickersToPack(_stickers.value, fromPackId = id, toPackId = DEFAULT_PACK_ID)
        persist(nextPacks, nextStickers)
        _packs.value = nextPacks
        _stickers.value = nextStickers
        return true
    }

    fun moveSticker(stickerId: String, packId: String): Boolean {
        val current = _stickers.value
        val sticker = current.firstOrNull { it.id == stickerId } ?: return false
        if (_packs.value.none { it.id == packId }) return false
        if (sticker.packId == packId) return true
        val next = current.map { if (it.id == stickerId) it.copy(packId = packId) else it }
        persist(_packs.value, next)
        _stickers.value = next
        return true
    }

    private fun defaultPackOnly(): List<StickerPack> =
        listOf(StickerPack(id = DEFAULT_PACK_ID, name = PACK_NAME, createdAt = 0L))

    /** The default pack is pinned first; user packs keep the order they were made in. */
    private fun mergeWithDefaultPack(packs: List<StickerPack>): List<StickerPack> {
        val userPacks = packs
            .filterNot { it.id == DEFAULT_PACK_ID }
            .distinctBy { it.id }
            .sortedBy { it.createdAt }
        return defaultPackOnly() + userPacks
    }

    private fun newPackId(taken: Set<String>, now: Long): String {
        val base = "pack_$now"
        if (base !in taken) return base
        var n = 2
        while ("${base}_$n" in taken) n++
        return "${base}_$n"
    }

    private fun persist(packs: List<StickerPack>, stickers: List<CustomStickerItem>) {
        runCatching {
            val dir = stickersDir
            if (!dir.exists()) dir.mkdirs()
            val payload = encodeStickerManifest(packs, stickers)
            val tmp = File(dir, "manifest.json.tmp")
            tmp.writeText(payload)
            if (!tmp.renameTo(manifestFile)) {
                manifestFile.writeText(payload)
                tmp.delete()
            }
        }
    }

    companion object {
        const val PACK_NAME = "My Stickers"
        const val DEFAULT_PACK_ID = "pack_my_stickers"

        @Volatile
        private var instance: CustomStickerStore? = null

        fun getInstance(context: Context): CustomStickerStore {
            return instance ?: synchronized(this) {
                instance ?: CustomStickerStore(context.applicationContext).also { instance = it }
            }
        }

        /** A store over a scratch folder, so a test can restart it without touching the real one. */
        internal fun createForTest(context: Context, dir: File): CustomStickerStore =
            CustomStickerStore(context.applicationContext, dir)
    }
}

private const val MAX_STICKER_PACK_NAME = 32
