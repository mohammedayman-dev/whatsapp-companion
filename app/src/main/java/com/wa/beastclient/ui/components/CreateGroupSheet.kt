package com.wa.beastclient.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.ContactEntity
import com.wa.beastclient.domain.contacts.ContactDirectory
import com.wa.beastclient.domain.groups.GroupFailure
import com.wa.beastclient.domain.groups.GroupLimits
import com.wa.beastclient.domain.groups.SubjectProblem
import com.wa.beastclient.domain.groups.checkSubject
import com.wa.beastclient.ui.screens.ContactAvatar
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTextSize

/** How many people a search shows at once: enough to scroll, few enough to stay smooth. */
private const val PICKER_RESULT_LIMIT = 120

/**
 * The create-a-group sheet: pick people, name the group, create it.
 *
 * The button stays off until there is a subject and at least one person, so a tap cannot produce
 * the two refusals WhatsApp would answer with anyway. What went wrong, if anything, is shown in
 * the sheet itself: a group that quietly did not appear is worse than an error.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupSheet(
    contacts: List<ContactEntity>,
    chats: List<ChatEntity>,
    ownJid: String,
    busy: Boolean,
    failure: GroupFailure?,
    onCreate: (subject: String, participants: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    var query by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf("") }
    // Insertion order keeps the people the user picked in the order they picked them.
    var picked by remember { mutableStateOf<List<String>>(emptyList()) }

    val people = remember(contacts, chats, ownJid) { groupPeople(contacts, chats, ownJid) }

    val shown = remember(people, query) {
        val q = query.trim().lowercase()
        val matching = if (q.isEmpty()) people.filter { it.isKnown } else {
            people.filter { it.displayName.lowercase().contains(q) || it.phone.contains(q) }
        }
        matching.take(PICKER_RESULT_LIMIT)
    }

    val subjectProblem = checkSubject(subject)
    val canCreate = !busy && picked.isNotEmpty() && subjectProblem == SubjectProblem.NONE

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.elevatedBar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
        ) {
            Text(
                text = stringResource(R.string.group_create_title),
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = WuppTextSize.Title
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = subject,
                onValueChange = { if (it.length <= GroupLimits.SUBJECT_MAX) subject = it },
                label = { Text(stringResource(R.string.group_create_subject_label), fontSize = WuppTextSize.BodySmall) },
                singleLine = true,
                isError = subject.isNotEmpty() && subjectProblem != SubjectProblem.NONE,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentGreen,
                    unfocusedBorderColor = colors.divider,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = appString(R.string.group_create_members_count, picked.size),
                color = colors.textSecondary,
                fontSize = WuppTextSize.BodySmall
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.group_create_search_people), fontSize = WuppTextSize.BodySmall) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentGreen,
                    unfocusedBorderColor = colors.divider,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )

            failure?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = groupFailureText(it),
                    color = Color(0xFFE57373),
                    fontSize = WuppTextSize.BodySmall
                )
            }

            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(vertical = 8.dp))

            if (shown.isEmpty()) {
                Text(
                    text = stringResource(R.string.group_create_no_people),
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.BodySmall,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(shown, key = { it.jid }) { person ->
                        val jid = person.phoneJid ?: person.jid
                        val isPicked = picked.contains(jid)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    picked = if (isPicked) picked - jid else picked + jid
                                }
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ContactAvatar(jid = jid, avatarPath = person.avatarPath, isGroup = false, size = 38.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = person.displayName,
                                    color = colors.textPrimary,
                                    fontSize = WuppTextSize.Body,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (person.phone.isNotBlank()) {
                                    Text(
                                        text = person.phone,
                                        color = colors.textSecondary,
                                        fontSize = WuppTextSize.Label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (isPicked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (isPicked) colors.accentGreen else colors.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss, enabled = !busy) {
                    Text(appString(R.string.group_cancel), color = colors.textSecondary, fontSize = WuppTextSize.Body)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { if (canCreate) onCreate(subject.trim(), picked) },
                    enabled = canCreate,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentGreen,
                        disabledContainerColor = colors.accentGreen.copy(alpha = 0.35f)
                    )
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.elevatedBar
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = if (busy) appString(R.string.group_create_busy) else appString(R.string.group_create_action),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (subjectProblem == SubjectProblem.TOO_LONG) {
                Text(
                    text = appString(R.string.group_subject_too_long, GroupLimits.SUBJECT_MAX),
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.Label
                )
            } else if (picked.isEmpty()) {
                Text(
                    text = stringResource(R.string.group_create_pick_people),
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.Label
                )
            }
        }
    }
}

/** One short sentence for each way a group action can fail. */
@Composable
fun groupFailureText(failure: GroupFailure): String = when (failure) {
    GroupFailure.NOT_ADMIN -> stringResource(R.string.group_failure_not_admin)
    GroupFailure.NOT_MEMBER -> stringResource(R.string.group_failure_not_member)
    GroupFailure.GROUP_GONE -> stringResource(R.string.group_failure_group_gone)
    GroupFailure.ALREADY_MEMBER -> stringResource(R.string.group_failure_already_member)
    GroupFailure.NOT_CONNECTED -> stringResource(R.string.group_failure_not_connected)
    GroupFailure.RATE_LIMITED -> stringResource(R.string.group_failure_rate_limited)
    GroupFailure.INVALID_INPUT -> stringResource(R.string.group_failure_invalid)
    GroupFailure.CONFLICT -> stringResource(R.string.group_failure_conflict)
    GroupFailure.REFUSED -> stringResource(R.string.group_failure_refused)
    GroupFailure.UNKNOWN -> stringResource(R.string.group_failure_unknown)
}

/** The same sentences for code that has no composable scope, such as a toast in a view model. */
fun groupFailureMessage(failure: GroupFailure): String = appString(
    when (failure) {
        GroupFailure.NOT_ADMIN -> R.string.group_failure_not_admin
        GroupFailure.NOT_MEMBER -> R.string.group_failure_not_member
        GroupFailure.GROUP_GONE -> R.string.group_failure_group_gone
        GroupFailure.ALREADY_MEMBER -> R.string.group_failure_already_member
        GroupFailure.NOT_CONNECTED -> R.string.group_failure_not_connected
        GroupFailure.RATE_LIMITED -> R.string.group_failure_rate_limited
        GroupFailure.INVALID_INPUT -> R.string.group_failure_invalid
        GroupFailure.CONFLICT -> R.string.group_failure_conflict
        GroupFailure.REFUSED -> R.string.group_failure_refused
        GroupFailure.UNKNOWN -> R.string.group_failure_unknown
    }
)

/** A small "busy" row for the member sheet, so a tap visibly does something while it waits. */
@Composable
fun GroupBusyRow(text: String) {
    val colors = LocalWaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.elevatedBar)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.accentGreen)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(text = text, color = colors.textSecondary, fontSize = WuppTextSize.BodySmall)
    }
}

/**
 * One entry per person a group can be built from, phone id only: a hidden-number id cannot be
 * added to a group on its own, and the phone id is what the bridge sends.
 */
private fun groupPeople(
    contacts: List<ContactEntity>,
    chats: List<ChatEntity>,
    ownJid: String
): List<com.wa.beastclient.domain.contacts.DirectoryPerson> =
    ContactDirectory.build(
        contacts = contacts,
        chats = chats,
        ownJid = ownJid,
        lidToPn = com.wa.beastclient.core.service.WaRealtimeService.persistedLidToPn
    )
        .filter { it.phoneJid != null }
        .sortedWith(
            compareByDescending<com.wa.beastclient.domain.contacts.DirectoryPerson> { it.isKnown }
                .thenByDescending { it.lastMessageTimestamp }
                .thenBy { it.displayName.lowercase() }
        )

/**
 * The add-people sheet for a group that already exists. People already in it are left out, so
 * the list is only ever showing names that would actually change something.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupAddMembersSheet(
    contacts: List<ContactEntity>,
    chats: List<ChatEntity>,
    ownJid: String,
    existingJids: Set<String>,
    busy: Boolean,
    failure: GroupFailure?,
    onAdd: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    var query by rememberSaveable { mutableStateOf("") }
    var picked by remember { mutableStateOf<List<String>>(emptyList()) }

    val lidToPn = com.wa.beastclient.core.service.WaRealtimeService.persistedLidToPn
    val candidates = remember(contacts, chats, ownJid, existingJids) {
        val taken = existingJids
            .flatMap { jid -> listOf(jid, ContactDirectory.canonicalJid(jid, lidToPn)) }
            .map { it.substringBefore("@") }
            .filter { it.isNotBlank() }
            .toSet()
        groupPeople(contacts, chats, ownJid).filter { person ->
            val phoneUser = (person.phoneJid ?: person.jid).substringBefore("@")
            phoneUser !in taken && person.jid.substringBefore("@") !in taken
        }
    }

    val shown = remember(candidates, query) {
        val q = query.trim().lowercase()
        val matching = if (q.isEmpty()) candidates.filter { it.isKnown } else {
            candidates.filter { it.displayName.lowercase().contains(q) || it.phone.contains(q) }
        }
        matching.take(PICKER_RESULT_LIMIT)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.elevatedBar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
        ) {
            Text(
                text = stringResource(R.string.group_add_members_title),
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = WuppTextSize.Title
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.group_create_search_people), fontSize = WuppTextSize.BodySmall) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentGreen,
                    unfocusedBorderColor = colors.divider,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )

            failure?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = groupFailureText(it), color = Color(0xFFE57373), fontSize = WuppTextSize.BodySmall)
            }

            HorizontalDivider(color = colors.divider, modifier = Modifier.padding(vertical = 8.dp))

            if (shown.isEmpty()) {
                Text(
                    text = stringResource(R.string.group_no_new_people),
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.BodySmall,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(shown, key = { it.jid }) { person ->
                        val jid = person.phoneJid ?: person.jid
                        val isPicked = picked.contains(jid)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { picked = if (isPicked) picked - jid else picked + jid }
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ContactAvatar(jid = jid, avatarPath = person.avatarPath, isGroup = false, size = 38.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = person.displayName,
                                    color = colors.textPrimary,
                                    fontSize = WuppTextSize.Body,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (person.phone.isNotBlank()) {
                                    Text(
                                        text = person.phone,
                                        color = colors.textSecondary,
                                        fontSize = WuppTextSize.Label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (isPicked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (isPicked) colors.accentGreen else colors.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss, enabled = !busy) {
                    Text(appString(R.string.group_cancel), color = colors.textSecondary, fontSize = WuppTextSize.Body)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { if (!busy && picked.isNotEmpty()) onAdd(picked) },
                    enabled = !busy && picked.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentGreen,
                        disabledContainerColor = colors.accentGreen.copy(alpha = 0.35f)
                    )
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.elevatedBar)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(appString(R.string.group_add_members_action), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Which member change the user asked for, so the result line can name it. */
enum class GroupChangeKind { ADD, REMOVE, PROMOTE, DEMOTE }

/**
 * What to tell the user after a member change: how many went through, and why the rest did not.
 * A refusal is never swallowed into a success, because a change that silently did nothing is the
 * thing that makes people distrust the button.
 */
fun groupChangeMessage(kind: GroupChangeKind, summary: com.wa.beastclient.domain.groups.ParticipantSummary): String {
    val failure = summary.failure
    if (summary.refused == 0) {
        return when (kind) {
            GroupChangeKind.ADD -> appString(R.string.group_added_n, summary.changed)
            GroupChangeKind.REMOVE -> appString(R.string.group_removed_n, summary.changed)
            GroupChangeKind.PROMOTE -> appString(R.string.group_promoted_n, summary.changed)
            GroupChangeKind.DEMOTE -> appString(R.string.group_demoted_n, summary.changed)
        }
    }
    if (summary.changed == 0) {
        return groupFailureMessage(failure ?: GroupFailure.UNKNOWN)
    }
    val partial = when (kind) {
        GroupChangeKind.ADD -> appString(R.string.group_added_partial, summary.changed, summary.refused)
        GroupChangeKind.REMOVE -> appString(R.string.group_removed_partial, summary.changed, summary.refused)
        GroupChangeKind.PROMOTE -> appString(R.string.group_promoted_partial, summary.changed, summary.refused)
        GroupChangeKind.DEMOTE -> appString(R.string.group_demoted_partial, summary.changed, summary.refused)
    }
    return partial + " " + groupFailureMessage(failure ?: GroupFailure.UNKNOWN)
}
