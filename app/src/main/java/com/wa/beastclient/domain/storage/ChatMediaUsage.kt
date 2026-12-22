package com.wa.beastclient.domain.storage

import com.wa.beastclient.data.db.MessageMediaRef

/** One chat's share of the media saved on this phone, for the storage screen. */
internal data class ChatMediaUsage(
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
