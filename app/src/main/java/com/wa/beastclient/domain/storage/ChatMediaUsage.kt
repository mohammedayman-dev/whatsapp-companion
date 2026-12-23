package com.wa.beastclient.domain.storage

import com.wa.beastclient.data.db.MessageMediaRef

/** One chat's share of the media saved on this phone, for the storage screen. */
data class ChatMediaUsage(
    val chatJid: String,
    /** Bytes that clearing this chat's downloaded media would free. */
    val bytes: Long,
    /** How many files that would remove. */
    val fileCount: Int
)

/**
 * Sizes the saved media chat by chat, biggest first.
 *
 * Each number comes from the same plan the "delete downloaded media" button would run for that
 * chat, so what the list promises is what the button frees. A file two chats both point at is
 * counted for neither, because deleting one chat's copy would leave the other message broken and
 * the plan keeps it.
 */
internal fun mediaUsageByChat(
    refs: List<MessageMediaRef>,
    sizeOf: (String) -> Long
): List<ChatMediaUsage> {
    val chatJids = refs.asSequence()
        .map { it.chatJid }
        .filter { it.isNotBlank() && it != STATUS_BROADCAST_JID }
        .toSet()
    return chatJids.mapNotNull { jid ->
        val plan = planDownloadedMediaCleanup(refs, jid)
        if (plan.files.isEmpty()) return@mapNotNull null
        val bytes = plan.files.sumOf { path -> sizeOf(path).coerceAtLeast(0L) }
        ChatMediaUsage(chatJid = jid, bytes = bytes, fileCount = plan.files.size)
    }.sortedWith(compareByDescending<ChatMediaUsage> { it.bytes }.thenBy { it.chatJid })
}

private const val STATUS_BROADCAST_JID = "status@broadcast"

/** What kind of thing a saved file is, for the storage screen's breakdown. */
enum class MediaKind { PHOTO, VIDEO, VOICE, AUDIO, DOCUMENT, STICKER, OTHER }

/** One kind's share of the media saved on this phone. */
data class MediaKindUsage(
    val kind: MediaKind,
    val bytes: Long,
    val fileCount: Int
)

/** WhatsApp's message type as a kind the user can pick in the storage screen. */
fun mediaKindOf(msgType: String): MediaKind = when (msgType.uppercase()) {
    "IMAGE", "VIEW_ONCE_IMAGE", "GIF" -> MediaKind.PHOTO
    "VIDEO", "VIEW_ONCE_VIDEO" -> MediaKind.VIDEO
    "PTT" -> MediaKind.VOICE
    "AUDIO" -> MediaKind.AUDIO
    "DOCUMENT" -> MediaKind.DOCUMENT
    "STICKER" -> MediaKind.STICKER
    else -> MediaKind.OTHER
}

/**
 * Sizes the saved media kind by kind, biggest first, using the same cleanup the delete runs so
 * the number shown is the space clearing that kind frees.
 */
internal fun mediaUsageByKind(
    refs: List<MessageMediaRef>,
    sizeOf: (String) -> Long
): List<MediaKindUsage> = MediaKind.values().mapNotNull { kind ->
    val plan = planMediaCleanup(refs) { mediaKindOf(it.msgType) == kind }
    if (plan.files.isEmpty()) return@mapNotNull null
    MediaKindUsage(
        kind = kind,
        bytes = plan.files.sumOf { path -> sizeOf(path).coerceAtLeast(0L) },
        fileCount = plan.files.size
    )
}.sortedWith(compareByDescending<MediaKindUsage> { it.bytes }.thenBy { it.kind.ordinal })
