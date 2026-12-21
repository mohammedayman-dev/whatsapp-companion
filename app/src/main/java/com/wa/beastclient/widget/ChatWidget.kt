package com.wa.beastclient.widget

import android.content.Context
import android.content.Intent
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wa.beastclient.MainActivity
import com.wa.beastclient.data.db.WaUiDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One chat as the widget shows it. */
data class WidgetChat(
    val name: String,
    val preview: String,
    val unread: Int,
    val timestamp: Long
)

/**
 * Home-screen widget: the newest chats with their last message and unread count.
 *
 * Locked and archived chats stay off the widget, because the widget is readable without unlocking
 * the app. Tapping the widget opens Wupp.
 */
class ChatWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val chats = loadChats(context)
        provideContent {
            ChatWidgetContent(chats)
        }
    }

    private suspend fun loadChats(context: Context): List<WidgetChat> = withContext(Dispatchers.IO) {
        runCatching {
            val dao = WaUiDatabase.getInstance(context).waDao()
            dao.getAllChatsOnce()
                .asSequence()
                .filter { !it.isArchived && !it.isLocked }
                .filter { it.lastMessageTimestamp > 0L || it.unreadCount > 0 }
                .sortedWith(compareByDescending<com.wa.beastclient.data.db.ChatEntity> { it.isPinned }
                    .thenByDescending { it.lastMessageTimestamp })
                .take(5)
                .map {
                    WidgetChat(
                        name = it.name.ifBlank { it.jid.substringBefore('@') },
                        preview = it.lastMessagePreview,
                        unread = it.unreadCount,
                        timestamp = it.lastMessageTimestamp
                    )
                }
                .toList()
        }.getOrDefault(emptyList())
    }
}

@Composable
private fun ChatWidgetContent(chats: List<WidgetChat>) {
    val context = LocalContext.current
    val background = ColorProvider(Color(0xFF0B141A))
    val primary = ColorProvider(Color(0xFFE9EDEF))
    val secondary = ColorProvider(Color(0xFF8696A0))
    val accent = ColorProvider(Color(0xFF25D366))

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(background)
            .padding(12.dp)
            .clickable(actionStartActivity(Intent(context, MainActivity::class.java)))
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Text(
                text = "Wupp",
                style = TextStyle(color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight()
            )
            Text(
                text = "Chats",
                style = TextStyle(color = secondary, fontSize = 11.sp)
            )
        }
        Spacer(modifier = GlanceModifier.height(6.dp))
        if (chats.isEmpty()) {
            Text(
                text = "No chats yet. Open Wupp to link your phone.",
                style = TextStyle(color = secondary, fontSize = 12.sp)
            )
        } else {
            chats.forEach { chat ->
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = chat.name,
                            maxLines = 1,
                            style = TextStyle(color = primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        )
                        if (chat.preview.isNotBlank()) {
                            Text(
                                text = chat.preview,
                                maxLines = 1,
                                style = TextStyle(color = secondary, fontSize = 11.sp)
                            )
                        }
                    }
                    if (chat.unread > 0) {
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = if (chat.unread > 99) "99+" else chat.unread.toString(),
                            style = TextStyle(color = ColorProvider(Color(0xFF0B141A)), fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            modifier = GlanceModifier
                                .background(accent)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Home-screen receiver for [ChatWidget]. */
class ChatWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ChatWidget()
}
