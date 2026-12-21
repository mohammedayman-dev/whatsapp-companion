package com.wa.beastclient.domain.security

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Remembers which locked chats have been opened with device authentication in this session.
 *
 * A locked chat is a chat the user marked as locked (the same flag that hides it behind the secret
 * code). With App Lock on, opening one asks for the device biometric or the phone's PIN first, so a
 * single chat can stay private while the rest of the app is open. The unlock lasts for the session:
 * it is forgotten when the process dies, and [lockAll] drops every one at once.
 */
object ChatLockSession {
    private val _unlockedChatJids = MutableStateFlow<Set<String>>(emptySet())
    val unlockedChatJids: StateFlow<Set<String>> = _unlockedChatJids.asStateFlow()

    fun isUnlocked(jid: String): Boolean = jid in _unlockedChatJids.value

    fun markUnlocked(jid: String) {
        _unlockedChatJids.value = _unlockedChatJids.value + jid
    }

    fun lock(jid: String) {
        _unlockedChatJids.value = _unlockedChatJids.value - jid
    }

    fun lockAll() {
        _unlockedChatJids.value = emptySet()
    }

    /**
     * Whether this phone can actually run the prompt. The gate only applies when it can, so a phone
     * with no biometrics and no screen lock can never end up with a chat that refuses to open.
     */
    fun canAuthenticate(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            manager.canAuthenticate(allowed) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            manager.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        }
    }
}
