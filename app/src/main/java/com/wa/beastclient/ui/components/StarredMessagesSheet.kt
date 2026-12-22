package com.wa.beastclient.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWuppUse24Hour
import com.wa.beastclient.ui.theme.WuppTextSize
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One row of the starred list, with the chat it came from already resolved. */
internal data class StarredMessageRow(
    val message: MessageEntity,
    val chatName: String
)

/**
 * Pairs starred messages with the chat each one came from, newest first, and drops messages whose
 * chat no longer exists. Kept separate from the composable so the pairing is testable.
 */
internal fun buildStarredRows(
    messages: List<MessageEntity>,
    chats: List<ChatEntity>
): List<StarredMessageRow> {
    val namesByJid = chats.associate { it.jid to it.name }
    return messages
        .asSequence()
        .filter { it.isStarred }
        .map { StarredMessageRow(it, namesByJid[it.chatJid]?.ifBlank { null } ?: it.chatJid.substringBefore("@")) }
        .sortedByDescending { it.message.timestamp }
        .toList()
}

/** What a starred message says, for the one-line preview: the text, or what kind of media it is. */
internal fun starredMessagePreview(message: MessageEntity): String {
    val body = message.body.trim()
    if (body.isNotEmpty()) return body
    return when (message.msgType.uppercase(Locale.ROOT)) {
        "IMAGE" -> appString(R.string.starred_messages_preview_photo)
        "VIDEO" -> appString(R.string.starred_messages_preview_video)
        "GIF" -> appString(R.string.starred_messages_preview_gif)
        "PTT", "AUDIO" -> appString(R.string.starred_messages_preview_voice)
        "STICKER" -> appString(R.string.starred_messages_preview_sticker)
        "DOCUMENT" -> appString(R.string.starred_messages_preview_document)
        "LOCATION" -> appString(R.string.starred_messages_preview_location)
        else -> appString(R.string.starred_messages_preview_message)
    }
}

internal fun formatStarredTimestamp(timestampMs: Long, use24Hour: Boolean): String {
    val pattern = if (use24Hour) "d MMM yyyy, HH:mm" else "d MMM yyyy, h:mm a"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestampMs))
}

/**
 * Every message the person starred, newest first, with the chat it came from. Tapping a row opens
 * that chat; the star on the row takes the message back out of the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StarredMessagesSheet(
    messages: List<MessageEntity>,
    chats: List<ChatEntity>,
    onJumpToChat: (String) -> Unit,
    onUnstar: (MessageEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    val use24Hour = LocalWuppUse24Hour.current
    val rows = buildStarredRows(messages, chats)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.appSurface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appString(R.string.ui_home_starred_messages),
                        color = colors.textPrimary,
                        fontSize = WuppTextSize.Title,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = appString(R.string.starred_messages_subtitle),
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.BodySmall
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = appString(R.string.common_close),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (rows.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = colors.textSecondary.copy(alpha = 0.5f),
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = appString(R.string.starred_messages_empty_title),
                        color = colors.textPrimary,
                        fontSize = WuppTextSize.Title,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = appString(R.string.starred_messages_empty_body),
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.BodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(rows, key = { it.message.id }) { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.elevatedBar)
                                .clickable { onJumpToChat(row.message.chatJid) }
                                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.chatName,
                                    color = colors.brightGreen,
                                    fontSize = WuppTextSize.BodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = starredMessagePreview(row.message),
                                    color = colors.textPrimary,
                                    fontSize = WuppTextSize.Body,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = formatStarredTimestamp(row.message.timestamp, use24Hour),
                                    color = colors.textSecondary,
                                    fontSize = WuppTextSize.BodySmall
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { onUnstar(row.message) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = appString(R.string.unstar_message),
                                    tint = colors.brightGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
