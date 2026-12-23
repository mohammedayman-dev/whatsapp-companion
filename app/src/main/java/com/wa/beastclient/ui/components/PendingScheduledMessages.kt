package com.wa.beastclient.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.domain.scheduling.ScheduledMessage
import com.wa.beastclient.domain.scheduling.formatScheduledDateTime
import com.wa.beastclient.ui.theme.WaColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize

/**
 * The message waiting to go out in this chat, drawn just above the message box with the clock time
 * it will leave at, so a scheduled message is never mistaken for one that already went.
 *
 * It sits above the box rather than as an extra row inside the transcript on purpose: the list
 * draws one row per message, and the code that jumps to a quoted message or to the unread line
 * counts in that same list. A row of our own would put every one of those jumps off by one.
 * Tapping it opens the chat's Scheduled list, where the text and time can still be changed.
 */
@Composable
fun PendingScheduledMessages(
    items: List<ScheduledMessage>,
    colors: WaColors,
    onClick: () -> Unit
) {
    if (items.isEmpty()) return
    val next = items.first()
    Surface(
        shape = RoundedCornerShape(WuppRadius.Medium),
        color = colors.elevatedBar,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = colors.accentGreen,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = appString(
                            R.string.scheduled_pending_marker,
                            formatScheduledDateTime(next.scheduledEpochMs)
                        ),
                        color = colors.accentGreen,
                        fontSize = WuppTextSize.Label,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (items.size > 1) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = appString(R.string.scheduled_pending_more, items.size - 1),
                            color = colors.textSecondary,
                            fontSize = WuppTextSize.Label,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = next.text,
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.Label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
