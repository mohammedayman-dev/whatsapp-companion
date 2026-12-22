package com.wa.beastclient.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTextSize

/**
 * One member in a group's Contact info list: avatar, the name shown for them, their number, the
 * admin badge, and the button that gives them a name only this phone uses.
 *
 * Pulled out of [ContactInfoScreen] so a screenshot test can render the real row instead of a
 * description of it.
 */
@Composable
fun GroupMemberRow(
    jid: String,
    avatarPath: String?,
    displayName: String,
    localName: String?,
    phone: String,
    isAdmin: Boolean,
    onClick: () -> Unit,
    onEditName: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.appSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ContactAvatar(
            jid = jid,
            avatarPath = avatarPath,
            isGroup = false,
            size = 44.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = localName ?: displayName,
                color = colors.textPrimary,
                fontSize = WuppTextSize.BodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = phone.ifBlank { appString(R.string.contact_info_private_whatsapp_id) },
                color = colors.textSecondary,
                fontSize = WuppTextSize.BodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isAdmin) {
            AdminBadge(colors.accentGreen, colors.brightGreen)
        }
        IconButton(onClick = onEditName) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = appString(R.string.chat_local_name_edit),
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * The field that gives one group member a name only this phone uses, with the two ways out of it:
 * remove the name, or leave it alone.
 */
@Composable
fun GroupNicknameDialog(
    memberName: String,
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onRemove: () -> Unit
) {
    val colors = LocalWaColors.current
    var draft by remember(memberName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = appString(R.string.chat_local_name_title, memberName),
                color = colors.textPrimary
            )
        },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(32) },
                singleLine = true,
                placeholder = {
                    Text(appString(R.string.chat_local_name_hint), color = colors.textSecondary)
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft) }) {
                Text(appString(R.string.common_save))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onRemove) {
                    Text(appString(R.string.chat_local_name_remove))
                }
                TextButton(onClick = onDismiss) {
                    Text(appString(R.string.common_cancel))
                }
            }
        }
    )
}
