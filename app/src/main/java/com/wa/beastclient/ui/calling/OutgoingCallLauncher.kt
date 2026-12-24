package com.wa.beastclient.ui.calling

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import com.wa.beastclient.R
import com.wa.beastclient.core.calling.CallStateManager
import com.wa.beastclient.core.calling.extractDialablePhoneDigits
import com.wa.beastclient.core.calling.isColdCallBlocked
import com.wa.beastclient.core.calling.isMetaAiCallBlocked
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.domain.stealth.CallBackendMode
import com.wa.beastclient.domain.stealth.GlobalStealthConfig
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTextSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Who a call is going to: the chat itself, or one member of a group. */
data class CallTarget(
    val jid: String,
    val name: String,
    val avatarPath: String? = null,
    val isGroup: Boolean = false
)

/**
 * Places a call with the same preconditions the chat header uses, so a call started from the
 * contact page behaves like one started from the chat: offline mode and a turned-off call backend
 * stop it before anything happens, the microphone (and camera, for video) are asked for first,
 * an unsaved number is confirmed, and the phone number is resolved the same way.
 *
 * The chat screen still keeps its own copy of this flow inline; it moves onto this once the screen
 * is restructured. Until then this is the only other caller.
 */
@Stable
class OutgoingCallLauncher internal constructor(
    private val start: (CallTarget, Boolean) -> Unit,
    private val setupState: SetupState
) {
    fun call(target: CallTarget, isVideo: Boolean) = start(target, isVideo)

    internal class SetupState {
        var visible by mutableStateOf(false)
        var fallbackDigits by mutableStateOf("")
        var pendingColdCall by mutableStateOf<Pair<CallTarget, Boolean>?>(null)
    }

    internal val setup = setupState
}

@Composable
fun rememberOutgoingCallLauncher(
    stealth: GlobalStealthConfig,
    isKnownTarget: (String) -> Boolean
): OutgoingCallLauncher {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val setupState = remember { OutgoingCallLauncher.SetupState() }
    var pendingPermission by remember { mutableStateOf<Pair<CallTarget, Boolean>?>(null) }

    suspend fun resolveDigits(jid: String): String = withContext(Dispatchers.IO) {
        val direct = extractDialablePhoneDigits(jid)
        if (direct.isNotEmpty()) {
            direct
        } else {
            val rawJson = WaRealtimeService.resolveParticipantNamesJson(jid)
            val entry = runCatching { JSONObject(rawJson).optJSONObject(jid) }.getOrNull()
            extractDialablePhoneDigits(
                jid,
                entry?.optString("altJid").orEmpty(),
                entry?.optString("phone").orEmpty()
            )
        }
    }

    fun dial(target: CallTarget, isVideo: Boolean) {
        scope.launch {
            val digits = if (target.isGroup) "" else resolveDigits(target.jid)
            if (!target.isGroup && digits.isEmpty()) {
                Toast.makeText(context, appString(R.string.chat_unable_to_resolve_contact_phone_number), Toast.LENGTH_SHORT).show()
                return@launch
            }
            CallStateManager.startOutgoingCall(
                context = context,
                peerJid = target.jid,
                peerName = target.name,
                peerAvatarPath = target.avatarPath,
                phoneDigits = digits,
                isVideo = isVideo,
                isGroup = target.isGroup
            )
        }
    }

    fun proceed(target: CallTarget, isVideo: Boolean) {
        if (isColdCallBlocked(isKnownTarget(target.jid), if (isKnownTarget(target.jid)) 1 else 0, target.isGroup)) {
            setupState.pendingColdCall = target to isVideo
        } else {
            dial(target, isVideo)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val pending = pendingPermission
        pendingPermission = null
        if (pending == null) return@rememberLauncherForActivityResult
        val (target, isVideo) = pending
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camGranted = !isVideo || grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (micGranted && camGranted) {
            proceed(target, isVideo)
        } else {
            Toast.makeText(
                context,
                if (isVideo) appString(R.string.chat_microphone_amp_camera_permissions_are_required)
                else appString(R.string.chat_microphone_permission_is_required_for_voice),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    return remember(stealth, permissionLauncher) {
        OutgoingCallLauncher(
            start = { target, isVideo ->
                if (isMetaAiCallBlocked(target.jid)) {
                    Toast.makeText(context, appString(R.string.chat_this_chat_doesn_t_support_whatsapp), Toast.LENGTH_SHORT).show()
                } else if (stealth.offlineMode) {
                    Toast.makeText(context, appString(R.string.chat_disable_offline_mode_to_place_calls), Toast.LENGTH_SHORT).show()
                } else if (stealth.callBackendMode == CallBackendMode.OFF) {
                    scope.launch {
                        setupState.fallbackDigits = if (target.isGroup) "" else resolveDigits(target.jid)
                        setupState.visible = true
                    }
                } else {
                    val missing = buildList {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                            add(Manifest.permission.RECORD_AUDIO)
                        }
                        if (isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                            add(Manifest.permission.CAMERA)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                        ) {
                            add(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                    }
                    if (missing.isEmpty()) {
                        proceed(target, isVideo)
                    } else {
                        pendingPermission = target to isVideo
                        permissionLauncher.launch(missing.toTypedArray())
                    }
                }
            },
            setupState = setupState
        )
    }
}

/**
 * The two questions the launcher can ask: the calling-setup sheet when the call backend is off,
 * and the confirmation before ringing a number that is not saved.
 */
@Composable
fun OutgoingCallLauncherDialogs(
    launcher: OutgoingCallLauncher,
    stealth: GlobalStealthConfig,
    ownJid: String
) {
    val context = LocalContext.current
    val colors = LocalWaColors.current
    val state = launcher.setup

    if (state.visible) {
        CallingSetupDialog(
            ownJid = ownJid,
            stealth = stealth,
            onDismiss = { state.visible = false },
            onCallViaOfficialApp = {
                state.visible = false
                CallStateManager.openOfficialWhatsApp(context, state.fallbackDigits)
            }
        )
    }

    state.pendingColdCall?.let { pending ->
        AlertDialog(
            onDismissRequest = { state.pendingColdCall = null },
            containerColor = colors.elevatedBar,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(stringResource(R.string.ui_chat_cold_call_safety_warning), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.ui_chat_this_number_isn_t_saved_2), fontSize = WuppTextSize.Body) },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.pendingColdCall = null
                        launcher.call(pending.first, pending.second)
                    }
                ) {
                    Text(stringResource(R.string.ui_chat_place_call_anyway), color = colors.antiDeleteRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { state.pendingColdCall = null }) {
                    Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
                }
            }
        )
    }
}
