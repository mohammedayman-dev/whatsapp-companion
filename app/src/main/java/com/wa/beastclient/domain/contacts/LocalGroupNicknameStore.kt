package com.wa.beastclient.domain.contacts

import android.content.Context
import android.content.SharedPreferences
import com.wa.beastclient.domain.accounts.AccountManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Names the user gives to people in a group, kept on this phone only.
 *
 * This is not the member label WhatsApp itself carries (see [MemberLabelStore]): that is the tag a
 * member sets for everyone. This one is the user's own name for somebody, shown instead of their
 * WhatsApp name wherever the group shows them, and nobody else ever sees it.
 *
 * Kept per account so switching accounts does not leak one account's names into another.
 */
object LocalGroupNicknameStore {
    private const val PREFS_BASE = "wupp_group_nicknames"
    private const val MAX_NICKNAMES = 2000
    private const val MAX_LENGTH = 32
    private const val SEP = '\u001F'

    private val nicknames = ConcurrentHashMap<String, String>()
    @Volatile private var loadedFor: String? = null

    /** Bumped on every change so screens redraw. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    /**
     * A name as the store keeps it: trimmed, single-spaced and capped. Null when nothing usable is
     * left, which is how a nickname is cleared.
     */
    internal fun sanitizeNickname(raw: String): String? {
        val cleaned = raw.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return null
        return cleaned.take(MAX_LENGTH)
    }

    internal fun key(groupJid: String, memberJid: String): String =
        "${groupJid.trim()}|${memberJid.trim()}"

    /** Encodes as `member|name`, the group already being part of the preference key. */
    internal fun encode(memberJid: String, nickname: String): String = "${memberJid.trim()}$SEP$nickname"

    internal fun decode(raw: String): Pair<String, String>? {
        val i = raw.indexOf(SEP)
        if (i <= 0) return null
        val member = raw.substring(0, i).trim()
        val nickname = raw.substring(i + 1)
        if (member.isEmpty() || nickname.isEmpty()) return null
        return member to nickname
    }

    /** Drops the in-memory copy so the next read goes back to preferences. Used by tests. */
    internal fun forgetCache() {
        synchronized(this) {
            nicknames.clear()
            loadedFor = null
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        AccountManager.getScopedPreferences(context.applicationContext, PREFS_BASE)

    private fun loadIfNeeded(context: Context) {
        val account = AccountManager.activeAccountId.value
        if (loadedFor == account) return
        synchronized(this) {
            if (loadedFor == account) return
            nicknames.clear()
            prefs(context).all.forEach { (groupJid, value) ->
                val raw = value as? String ?: return@forEach
                raw.split('\n').forEach { line ->
                    val entry = decode(line) ?: return@forEach
                    nicknames[key(groupJid, entry.first)] = entry.second
                }
            }
            loadedFor = account
        }
    }

    /** The user's own name for this member in this group, or null when they never set one. */
    fun nicknameFor(context: Context, groupJid: String, memberJid: String): String? {
        loadIfNeeded(context)
        return nicknames[key(groupJid, memberJid)]
    }

    /**
     * Sets the user's name for a member. A blank name removes it. Returns true when something
     * actually changed, so callers can skip a toast when nothing did.
     */
    fun setNickname(context: Context, groupJid: String, memberJid: String, raw: String): Boolean {
        val group = groupJid.trim()
        val member = memberJid.trim()
        if (group.isEmpty() || member.isEmpty()) return false
        loadIfNeeded(context)
        val cleaned = sanitizeNickname(raw)
        val current = nicknames[key(group, member)]
        if (cleaned == current) return false
        if (cleaned == null) {
            nicknames.remove(key(group, member))
        } else {
            if (nicknames.size >= MAX_NICKNAMES && !nicknames.containsKey(key(group, member))) return false
            nicknames[key(group, member)] = cleaned
        }
        persist(context, group)
        _version.value = _version.value + 1
        return true
    }

    /**
     * The same lookup over several spellings of one member, because a group can name the same
     * person by phone JID and by LID and the user's name has to survive both.
     */
    fun nicknameForAny(context: Context, groupJid: String, memberJids: Collection<String>): String? {
        loadIfNeeded(context)
        for (jid in memberJids) {
            val clean = jid.trim()
            if (clean.isEmpty()) continue
            nicknames[key(groupJid, clean)]?.let { return it }
        }
        return null
    }

    /** Every nickname the user set for one group, member JID to name. */
    fun nicknamesFor(context: Context, groupJid: String): Map<String, String> {
        loadIfNeeded(context)
        val prefix = "${groupJid.trim()}|"
        return nicknames.entries
            .filter { it.key.startsWith(prefix) }
            .associate { it.key.removePrefix(prefix) to it.value }
    }

    private fun persist(context: Context, groupJid: String) {
        val prefix = "$groupJid|"
        val lines = nicknames.entries
            .filter { it.key.startsWith(prefix) }
            .mapNotNull { (k, v) -> encode(k.removePrefix(prefix), v) }
        val editor = prefs(context).edit()
        if (lines.isEmpty()) editor.remove(groupJid) else editor.putString(groupJid, lines.joinToString("\n"))
        editor.apply()
    }
}
