package com.wa.beastclient.domain.groups

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Locale

/**
 * Creating groups and changing who is in them.
 *
 * The UI never talks to the bridge directly: it calls [GroupOperations], which applies the rules
 * first (a member who is not an admin is not offered a button that WhatsApp would refuse) and
 * then reports what actually happened, refusal included. That keeps the decisions testable on a
 * plain JVM, where the failure paths and the permission rules are the part worth testing.
 */

/** Why a group action did not happen, in terms one short line of UI can name. */
enum class GroupFailure {
    /** The server said 403: only an admin can do that here. */
    NOT_ADMIN,

    /** The server said you are not in this group any more. */
    NOT_MEMBER,

    /** The group no longer exists (404). */
    GROUP_GONE,

    /** The person is already in the group (409). */
    ALREADY_MEMBER,

    /** There is no connection right now, so nothing was sent. */
    NOT_CONNECTED,

    /** WhatsApp is holding group requests back for a moment. */
    RATE_LIMITED,

    /** The app refused before sending: empty subject, too long, nobody picked. */
    INVALID_INPUT,

    /** Something changed under us, such as the description, and the action needs another try. */
    CONFLICT,

    /** The server refused for a reason of its own. */
    REFUSED,

    /** Nothing told us what went wrong. */
    UNKNOWN
}

/** What a group action produced: the value, or why there is none. */
sealed interface GroupResult<out T> {
    data class Ok<T>(val value: T) : GroupResult<T>
    data class Failed(val failure: GroupFailure, val detail: String = "") : GroupResult<Nothing>
}

/** The group that was created, as the server described it. */
data class CreatedGroup(
    val jid: String,
    val subject: String,
    val participants: List<String>
)

/** One participant's answer from an add, remove, promote or demote. */
data class ParticipantChange(
    val jid: String,
    val phoneJid: String,
    val ok: Boolean,
    val status: String,
    val reason: String
) {
    val failure: GroupFailure? get() = if (ok) null else failureFromParticipantReason(reason)
}

/** How a batch of participant changes ended, in the terms the user hears it in. */
data class ParticipantSummary(
    val changed: Int,
    val refused: Int,
    val failure: GroupFailure?
) {
    val allChanged: Boolean get() = refused == 0 && changed > 0
    val noneChanged: Boolean get() = changed == 0
}

/** The engine's per-participant word for a refusal. */
fun failureFromParticipantReason(reason: String): GroupFailure = when (reason) {
    "forbidden" -> GroupFailure.NOT_ADMIN
    "not_member" -> GroupFailure.NOT_MEMBER
    "conflict" -> GroupFailure.ALREADY_MEMBER
    "not_acceptable" -> GroupFailure.REFUSED
    "server" -> GroupFailure.REFUSED
    else -> GroupFailure.REFUSED
}

/**
 * Reads the tag the bridge puts before the first colon of an error message. A message without a
 * known tag is [GroupFailure.UNKNOWN] rather than a guess, so the app says "that did not work"
 * instead of claiming something it cannot know.
 */
fun failureFromBridgeMessage(message: String?): GroupFailure {
    val tag = message.orEmpty().substringBefore(':').trim().lowercase(Locale.ROOT)
    return when (tag) {
        "forbidden" -> GroupFailure.NOT_ADMIN
        "not_member" -> GroupFailure.NOT_MEMBER
        "not_found" -> GroupFailure.GROUP_GONE
        "offline" -> GroupFailure.NOT_CONNECTED
        "rate_limited" -> GroupFailure.RATE_LIMITED
        "invalid" -> GroupFailure.INVALID_INPUT
        "conflict" -> GroupFailure.CONFLICT
        "server", "failed" -> GroupFailure.REFUSED
        else -> GroupFailure.UNKNOWN
    }
}

/** WhatsApp's limits, checked before a request goes out. */
object GroupLimits {
    /** Group subjects are capped at 100 characters by the protocol. */
    const val SUBJECT_MAX = 100

    /** Descriptions are capped at 2048 characters. */
    const val DESCRIPTION_MAX = 2048

    /** How many people one group holds. */
    const val PARTICIPANTS_MAX = 1024
}

/** What is wrong with a subject the user typed, if anything. */
enum class SubjectProblem { NONE, EMPTY, TOO_LONG }

fun checkSubject(raw: String): SubjectProblem {
    val trimmed = raw.trim()
    return when {
        trimmed.isEmpty() -> SubjectProblem.EMPTY
        trimmed.length > GroupLimits.SUBJECT_MAX -> SubjectProblem.TOO_LONG
        else -> SubjectProblem.NONE
    }
}

/** Descriptions may be empty: an empty description clears the one the group has. */
fun checkDescription(raw: String): SubjectProblem {
    val trimmed = raw.trim()
    return if (trimmed.length > GroupLimits.DESCRIPTION_MAX) SubjectProblem.TOO_LONG else SubjectProblem.NONE
}

/** What is wrong with the people picked for a new group. */
enum class ParticipantsProblem { NONE, NOBODY_PICKED, TOO_MANY }

fun checkNewGroupParticipants(count: Int): ParticipantsProblem = when {
    count < 1 -> ParticipantsProblem.NOBODY_PICKED
    count > GroupLimits.PARTICIPANTS_MAX -> ParticipantsProblem.TOO_MANY
    else -> ParticipantsProblem.NONE
}

/**
 * Who may do what. Applied before the request, so a person is not shown a button that WhatsApp
 * will refuse, and again on the answer, because the server is the one that decides.
 */
object GroupPermissions {
    /** Adding someone needs admin rights. */
    fun canAddParticipants(selfIsAdmin: Boolean): Boolean = selfIsAdmin

    /**
     * Removing someone else needs admin rights, and an admin cannot be removed by another admin:
     * they have to be demoted first. Removing yourself is leaving, which is always allowed.
     */
    fun canRemoveParticipant(selfIsAdmin: Boolean, targetIsAdmin: Boolean, targetIsSelf: Boolean): Boolean =
        if (targetIsSelf) true else selfIsAdmin && !targetIsAdmin

    /** Making someone an admin needs admin rights, and only a member can be promoted. */
    fun canPromoteParticipant(selfIsAdmin: Boolean, targetIsAdmin: Boolean, targetIsSelf: Boolean): Boolean =
        selfIsAdmin && !targetIsAdmin && !targetIsSelf

    /** Taking admin rights back needs admin rights, and only an admin can be demoted. */
    fun canDemoteParticipant(selfIsAdmin: Boolean, targetIsAdmin: Boolean, targetIsSelf: Boolean): Boolean =
        selfIsAdmin && targetIsAdmin && !targetIsSelf

    /**
     * The subject, description and invite link are editable by everyone in a group where only
     * admins can edit group info is off, and by admins only where it is on.
     */
    fun canEditGroupInfo(selfIsAdmin: Boolean, infoLocked: Boolean): Boolean = selfIsAdmin || !infoLocked

    /**
     * Anyone can leave, except the last admin: WhatsApp has no group without an admin, so that
     * person has to make someone else an admin first.
     */
    fun canLeaveGroup(selfIsAdmin: Boolean, adminCount: Int): Boolean = !(selfIsAdmin && adminCount <= 1)
}

/** Parses the `{"results": [...]}` answer of a participant change. */
fun parseParticipantChanges(raw: String): List<ParticipantChange> {
    val root = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return emptyList()
    val results = root["results"] as? JsonArray ?: return emptyList()
    return results.mapNotNull { element ->
        val row = element as? JsonObject ?: return@mapNotNull null
        ParticipantChange(
            jid = row.string("jid"),
            phoneJid = row.string("phoneJid"),
            ok = row.boolean("ok"),
            status = row.string("status"),
            reason = row.string("reason")
        )
    }
}

/** Parses `{jid, subject, participantCount, participants}` from a create. */
fun parseCreatedGroup(raw: String): CreatedGroup? {
    val root = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
    val jid = root.string("jid")
    if (jid.isBlank()) return null
    val participants = (root["participants"] as? JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.content }
        ?.filter { it.isNotBlank() }
        .orEmpty()
    return CreatedGroup(jid = jid, subject = root.string("subject"), participants = participants)
}

/**
 * What a group's info screen shows: the name, the description, the invite link, and who may
 * change them. Read once when the screen opens, and again after every change.
 */
data class GroupInfo(
    val jid: String,
    val subject: String,
    val description: String,
    val inviteLink: String,
    /** True when only admins may change the group's info. */
    val isLocked: Boolean,
    val participantCount: Int,
    val adminJids: Set<String>
)

/** Parses the bridge's group info answer, or null when it is not one. */
fun parseGroupInfo(raw: String): GroupInfo? {
    val root = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
    val jid = root.string("jid")
    if (jid.isBlank()) return null
    val admins = (root["participants"] as? JsonArray)
        ?.mapNotNull { element ->
            val participant = element as? JsonObject ?: return@mapNotNull null
            if (!participant.boolean("isAdmin") && !participant.boolean("isSuperAdmin")) return@mapNotNull null
            participant.string("jid").ifBlank { participant.string("phoneJid") }.ifBlank { null }
        }
        .orEmpty()
        .toSet()
    return GroupInfo(
        jid = jid,
        subject = root.string("subject"),
        description = root.string("description"),
        inviteLink = root.string("inviteLink"),
        isLocked = root.boolean("isLocked"),
        participantCount = root.string("participantCount").toIntOrNull() ?: 0,
        adminJids = admins
    )
}

/** Reads one field of a `{field: "..."}` answer. */
fun parseField(raw: String, field: String): String {
    val root = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return ""
    return root.string(field)
}

private fun JsonObject.string(key: String): String =
    (this[key] as? JsonPrimitive)?.content.orEmpty()

private fun JsonObject.boolean(key: String): Boolean =
    (this[key] as? JsonPrimitive)?.content?.equals("true", ignoreCase = true) == true

/** Joins participant JIDs the way the bridge takes them. */
fun participantsCsv(jids: List<String>): String =
    jids.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(",")

/**
 * Counts a batch and names the failure that explains the refusals, with a refusal for not being
 * an admin winning over any other: it is the one the person can act on.
 */
fun summarizeParticipantChanges(changes: List<ParticipantChange>): ParticipantSummary {
    val changed = changes.count { it.ok }
    val refusals = changes.filterNot { it.ok }
    val failure = when {
        refusals.isEmpty() -> null
        refusals.any { it.failure == GroupFailure.NOT_ADMIN } -> GroupFailure.NOT_ADMIN
        else -> refusals.first().failure
    }
    return ParticipantSummary(changed = changed, refused = refusals.size, failure = failure)
}

/** The calls the operations need. The real one is the native bridge; the tests pass a fake. */
interface GroupBridge {
    fun createGroup(subject: String, participantsCsv: String): String
    fun addParticipants(groupJid: String, participantsCsv: String): String
    fun removeParticipants(groupJid: String, participantsCsv: String): String
    fun promoteParticipants(groupJid: String, participantsCsv: String): String
    fun demoteParticipants(groupJid: String, participantsCsv: String): String
    fun leaveGroup(groupJid: String)
    fun setSubject(groupJid: String, subject: String): String
    fun setDescription(groupJid: String, description: String): String
    fun inviteLink(groupJid: String, reset: Boolean): String
}

/**
 * The operations the app performs. Inputs are checked here, the bridge is called once per
 * action, and whatever comes back, including a thrown bridge error, becomes a [GroupResult].
 */
class GroupOperations(private val bridge: GroupBridge) {

    fun createGroup(subject: String, participants: List<String>): GroupResult<CreatedGroup> {
        when (checkSubject(subject)) {
            SubjectProblem.EMPTY -> return GroupResult.Failed(GroupFailure.INVALID_INPUT, "empty subject")
            SubjectProblem.TOO_LONG -> return GroupResult.Failed(GroupFailure.INVALID_INPUT, "subject too long")
            SubjectProblem.NONE -> Unit
        }
        when (checkNewGroupParticipants(participants.size)) {
            ParticipantsProblem.NOBODY_PICKED ->
                return GroupResult.Failed(GroupFailure.INVALID_INPUT, "no participants")
            ParticipantsProblem.TOO_MANY ->
                return GroupResult.Failed(GroupFailure.INVALID_INPUT, "too many participants")
            ParticipantsProblem.NONE -> Unit
        }
        return call("create group") { bridge.createGroup(subject.trim(), participantsCsv(participants)) }
            .flatMap { raw ->
                parseCreatedGroup(raw)?.let { GroupResult.Ok(it) }
                    ?: GroupResult.Failed(GroupFailure.UNKNOWN, "no group came back")
            }
    }

    fun addParticipants(groupJid: String, participants: List<String>): GroupResult<List<ParticipantChange>> {
        if (participants.isEmpty()) return GroupResult.Failed(GroupFailure.INVALID_INPUT, "nobody picked")
        if (participants.size > GroupLimits.PARTICIPANTS_MAX) {
            return GroupResult.Failed(GroupFailure.INVALID_INPUT, "too many participants")
        }
        return change("add participants") { bridge.addParticipants(groupJid, participantsCsv(participants)) }
    }

    fun removeParticipants(groupJid: String, participants: List<String>): GroupResult<List<ParticipantChange>> {
        if (participants.isEmpty()) return GroupResult.Failed(GroupFailure.INVALID_INPUT, "nobody picked")
        return change("remove participants") { bridge.removeParticipants(groupJid, participantsCsv(participants)) }
    }

    fun promoteParticipants(groupJid: String, participants: List<String>): GroupResult<List<ParticipantChange>> {
        if (participants.isEmpty()) return GroupResult.Failed(GroupFailure.INVALID_INPUT, "nobody picked")
        return change("promote participants") { bridge.promoteParticipants(groupJid, participantsCsv(participants)) }
    }

    fun demoteParticipants(groupJid: String, participants: List<String>): GroupResult<List<ParticipantChange>> {
        if (participants.isEmpty()) return GroupResult.Failed(GroupFailure.INVALID_INPUT, "nobody picked")
        return change("demote participants") { bridge.demoteParticipants(groupJid, participantsCsv(participants)) }
    }

    fun leaveGroup(groupJid: String): GroupResult<Unit> =
        call("leave group") {
            bridge.leaveGroup(groupJid)
            ""
        }.map { }

    fun setSubject(groupJid: String, subject: String): GroupResult<String> {
        when (checkSubject(subject)) {
            SubjectProblem.EMPTY -> return GroupResult.Failed(GroupFailure.INVALID_INPUT, "empty subject")
            SubjectProblem.TOO_LONG -> return GroupResult.Failed(GroupFailure.INVALID_INPUT, "subject too long")
            SubjectProblem.NONE -> Unit
        }
        return call("change subject") { bridge.setSubject(groupJid, subject.trim()) }
            .map { parseField(it, "subject").ifBlank { subject.trim() } }
    }

    fun setDescription(groupJid: String, description: String): GroupResult<String> {
        if (checkDescription(description) == SubjectProblem.TOO_LONG) {
            return GroupResult.Failed(GroupFailure.INVALID_INPUT, "description too long")
        }
        return call("change description") { bridge.setDescription(groupJid, description.trim()) }
            .map { parseField(it, "description") }
    }

    fun inviteLink(groupJid: String, reset: Boolean): GroupResult<String> =
        call(if (reset) "reset invite link" else "read invite link") { bridge.inviteLink(groupJid, reset) }
            .flatMap { raw ->
                val link = parseField(raw, "link")
                if (link.isBlank()) GroupResult.Failed(GroupFailure.UNKNOWN, "no link came back")
                else GroupResult.Ok(link)
            }

    private fun change(
        operation: String,
        block: () -> String
    ): GroupResult<List<ParticipantChange>> = call(operation, block).flatMap { raw ->
        val changes = parseParticipantChanges(raw)
        if (changes.isEmpty()) GroupResult.Failed(GroupFailure.UNKNOWN, "no answer for anybody")
        else GroupResult.Ok(changes)
    }

    /** Runs one bridge call and turns a throw into a failure with the tag the bridge used. */
    private fun <T> call(operation: String, block: () -> T): GroupResult<T> = try {
        GroupResult.Ok(block())
    } catch (t: Throwable) {
        GroupResult.Failed(failureFromBridgeMessage(t.message), "$operation: ${t.message.orEmpty()}")
    }
}

private fun <T, R> GroupResult<T>.map(transform: (T) -> R): GroupResult<R> = when (this) {
    is GroupResult.Ok -> GroupResult.Ok(transform(value))
    is GroupResult.Failed -> this
}

private fun <T, R> GroupResult<T>.flatMap(transform: (T) -> GroupResult<R>): GroupResult<R> = when (this) {
    is GroupResult.Ok -> transform(value)
    is GroupResult.Failed -> this
}

/**
 * The group action running right now, so a screen can disable its buttons while one is in
 * flight and show what happened when it ends. One action at a time is deliberate: two changes to
 * the same member list at once would race on a list the server has to merge.
 */
class GroupActionTracker {
    private val _running = MutableStateFlow<String?>(null)

    /** The operation in flight, or null when nothing is. */
    val running: StateFlow<String?> = _running.asStateFlow()

    private val _lastFailure = MutableStateFlow<GroupFailure?>(null)

    /** The failure of the last action, cleared when the next one starts. */
    val lastFailure: StateFlow<GroupFailure?> = _lastFailure.asStateFlow()

    fun begin(operation: String) {
        _lastFailure.value = null
        _running.value = operation
    }

    fun finish() {
        _running.value = null
    }

    fun fail(failure: GroupFailure) {
        _lastFailure.value = failure
        _running.value = null
    }

    /** True when an action is already in flight, so a second tap is dropped instead of sent. */
    fun isBusy(): Boolean = _running.value != null
}
