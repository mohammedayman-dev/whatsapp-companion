package com.wa.beastclient.domain.drafts

import android.content.Context
import android.content.SharedPreferences
import com.wa.beastclient.domain.accounts.AccountManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal fun normalizeDraftText(raw: String): String =
    if (raw.isBlank()) "" else raw

/**
 * Persists unsent per-chat message drafts across screen exits and app restarts,
 * scoped per active account.
 */
object ChatDraftManager {
    private const val PREFS_NAME = "wupp_chat_drafts"

    /** Long enough to swallow a typed word, short enough that a crash cannot eat more than a beat. */
    private const val WRITE_DELAY_MS = 500L
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writer = DraftWriteQueue(writeScope, WRITE_DELAY_MS) { storageKey, text ->
        persist(storageKey, text)
    }

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _drafts = MutableStateFlow<Map<String, String>>(emptyMap())
    val drafts: StateFlow<Map<String, String>> = _drafts.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
        reloadForActiveAccount()
    }

    @Synchronized
    fun reloadForActiveAccount() {
        // Anything typed under the previous account must land under that account's prefix.
        writer.flush()
        val sp = prefs ?: return
        val prefix = accountPrefix()
        val loaded = linkedMapOf<String, String>()
        for ((key, value) in sp.all) {
            if (key.startsWith(prefix) && value is String && value.isNotBlank()) {
                val chatJid = key.removePrefix(prefix)
                if (chatJid.isNotBlank()) {
                    loaded[chatJid] = value
                }
            }
        }
        _drafts.value = loaded
    }

    fun getDraft(chatJid: String): String {
        val cleanJid = chatJid.trim()
        if (cleanJid.isEmpty()) return ""
        return _drafts.value[cleanJid]
            ?: prefs?.getString(storageKey(cleanJid), null)?.takeIf { it.isNotBlank() }.orEmpty()
    }

    fun saveDraft(chatJid: String, rawText: String) {
        val cleanJid = chatJid.trim()
        if (cleanJid.isEmpty()) return
        val normalized = normalizeDraftText(rawText)
        val current = _drafts.value[cleanJid].orEmpty()
        if (current == normalized) return

        val next = _drafts.value.toMutableMap()
        if (normalized.isEmpty()) {
            next.remove(cleanJid)
        } else {
            next[cleanJid] = normalized
        }
        _drafts.value = next

        // The composer already shows the newest text; the disk catches up once the typing pauses.
        // The key is resolved here, not at write time, so an account switch cannot move the draft.
        writer.schedule(storageKey(cleanJid), normalized)
    }

    /** Writes every draft still waiting, for the moment the app leaves the foreground. */
    fun flushDrafts() = writer.flush()

    private fun persist(storageKey: String, normalized: String) {
        prefs?.edit()?.apply {
            if (normalized.isEmpty()) {
                remove(storageKey)
            } else {
                putString(storageKey, normalized)
            }
            apply()
        }
    }

    private fun accountPrefix(): String = "${AccountManager.activeAccountId.value}::"

    private fun storageKey(chatJid: String): String = "${accountPrefix()}$chatJid"
}
