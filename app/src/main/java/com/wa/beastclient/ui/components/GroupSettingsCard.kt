package com.wa.beastclient.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.domain.groups.GroupLimits
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTextSize

/**
 * The group's own settings: its name, its description and its invite link.
 *
 * Everything here is what WhatsApp already lets a group admin change, so nothing is offered that
 * the engine cannot do. Where only admins may change the info, the rows show the values but no
 * edit button, and a line at the bottom says why.
 */
@Composable
fun GroupSettingsCard(
    subject: String,
    description: String,
    inviteLink: String,
    canEditInfo: Boolean,
    busy: Boolean,
    onSaveSubject: (String) -> Unit,
    onSaveDescription: (String) -> Unit,
    onResetInvite: () -> Unit,
    onCopyLink: () -> Unit
) {
    val colors = LocalWaColors.current
    var editingSubject by remember { mutableStateOf(false) }
    var editingDescription by remember { mutableStateOf(false) }
    var confirmingReset by remember { mutableStateOf(false) }

    Surface(
        color = colors.appSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            Text(
                text = appString(R.string.group_settings_title),
                color = colors.textSecondary,
                fontSize = WuppTextSize.Label,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )

            SettingsLine(
                label = appString(R.string.group_create_subject_label),
                value = subject.ifBlank { appString(R.string.group_subject_empty) },
                action = if (canEditInfo && !busy) {
                    { editingSubject = true }
                } else null,
                actionIcon = Icons.Rounded.Edit,
                actionLabel = appString(R.string.group_edit)
            )

            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 14.dp))

            SettingsLine(
                label = appString(R.string.group_description_label),
                value = description.ifBlank { appString(R.string.group_description_empty) },
                action = if (canEditInfo && !busy) {
                    { editingDescription = true }
                } else null,
                actionIcon = Icons.Rounded.Edit,
                actionLabel = appString(R.string.group_edit)
            )

            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 14.dp))

            SettingsLine(
                label = appString(R.string.group_invite_link_label),
                value = inviteLink.ifBlank { appString(R.string.group_invite_link_empty) },
                action = if (inviteLink.isNotBlank()) onCopyLink else null,
                actionIcon = Icons.Rounded.ContentCopy,
                actionLabel = appString(R.string.group_copy_link)
            )

            if (canEditInfo) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !busy) { confirmingReset = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = colors.accentGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = appString(R.string.group_reset_invite),
                        color = colors.accentGreen,
                        fontSize = WuppTextSize.Body
                    )
                }
            } else {
                Text(
                    text = appString(R.string.group_info_read_only),
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.Label,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }

    if (editingSubject) {
        TextEntryDialog(
            title = appString(R.string.group_create_subject_label),
            initial = subject,
            maxLength = GroupLimits.SUBJECT_MAX,
            confirmLabel = appString(R.string.group_save),
            onConfirm = {
                editingSubject = false
                onSaveSubject(it)
            },
            onDismiss = { editingSubject = false }
        )
    }

    if (editingDescription) {
        TextEntryDialog(
            title = appString(R.string.group_description_label),
            initial = description,
            maxLength = GroupLimits.DESCRIPTION_MAX,
            confirmLabel = appString(R.string.group_save),
            multiline = true,
            onConfirm = {
                editingDescription = false
                onSaveDescription(it)
            },
            onDismiss = { editingDescription = false }
        )
    }

    if (confirmingReset) {
        AlertDialog(
            onDismissRequest = { confirmingReset = false },
            containerColor = colors.elevatedBar,
            title = { Text(appString(R.string.group_reset_invite_confirm_title), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.group_reset_invite_confirm_body), color = colors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingReset = false
                    onResetInvite()
                }) {
                    Text(appString(R.string.group_confirm_reset), color = colors.accentGreen, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingReset = false }) {
                    Text(appString(R.string.group_cancel), color = colors.textSecondary)
                }
            }
        )
    }
}

/** One label/value row with an optional action on the right. */
@Composable
private fun SettingsLine(
    label: String,
    value: String,
    action: (() -> Unit)?,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector,
    actionLabel: String
) {
    val colors = LocalWaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, color = colors.textSecondary, fontSize = WuppTextSize.Label)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                color = colors.textPrimary,
                fontSize = WuppTextSize.Body,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (action != null) {
            IconButton(onClick = action, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = actionIcon,
                    contentDescription = actionLabel,
                    tint = colors.accentGreen,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** A one-field dialog for the name or the description. */
@Composable
private fun TextEntryDialog(
    title: String,
    initial: String,
    maxLength: Int,
    confirmLabel: String,
    multiline: Boolean = false,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    var draft by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedBar,
        title = { Text(title, color = colors.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= maxLength) draft = it },
                singleLine = !multiline,
                minLines = if (multiline) 3 else 1,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentGreen,
                    unfocusedBorderColor = colors.divider,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(draft) },
                enabled = draft.trim() != initial.trim()
            ) {
                Text(confirmLabel, color = colors.accentGreen, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(appString(R.string.group_cancel), color = colors.textSecondary)
            }
        }
    )
}
