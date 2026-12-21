package com.wa.beastclient.ui.components

import com.wa.beastclient.core.i18n.appString

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.wa.beastclient.R
import com.wa.beastclient.domain.backup.ChatBackupManager
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.contrastingContentColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which half of the chat backup the dialog shows. */
enum class ChatBackupMode { BACKUP, RESTORE }

/**
 * Back up or restore the chat database and its media as one encrypted file.
 *
 * The passphrase is never stored. Losing it means the file cannot be opened, which the dialog says
 * plainly before anything is written.
 */
@Composable
fun ChatBackupDialog(
    mode: ChatBackupMode,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var passphrase by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var includeMedia by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun reset() {
        status = null
        result = null
        error = null
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        reset()
        scope.launch {
            try {
                val outcome = ChatBackupManager.createBackup(
                    context = context,
                    uri = uri,
                    passphrase = passphrase.toCharArray(),
                    includeMedia = includeMedia,
                    onProgress = { status = it }
                )
                val mb = outcome.bytes / (1024.0 * 1024.0)
                result = context.getString(
                    R.string.chat_backup_done,
                    String.format(java.util.Locale.US, "%.1f", mb),
                    outcome.files
                )
                status = null
                passphrase = ""
                confirmation = ""
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: context.getString(R.string.chat_backup_failed)
                status = null
            } finally {
                busy = false
            }
        }
    }

    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        reset()
        scope.launch {
            try {
                val outcome = withContext(Dispatchers.IO) {
                    ChatBackupManager.restoreBackup(
                        context = context,
                        uri = uri,
                        passphrase = passphrase.toCharArray(),
                        onProgress = { status = it }
                    )
                }
                result = context.getString(R.string.chat_restore_done, outcome.files)
                status = null
                passphrase = ""
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: context.getString(R.string.chat_backup_failed)
                status = null
            } finally {
                busy = false
            }
        }
    }

    val isBackup = mode == ChatBackupMode.BACKUP
    val passphraseLongEnough = passphrase.length >= ChatBackupManager.MIN_PASSPHRASE_LENGTH
    val canStart = !busy && passphraseLongEnough &&
        (!isBackup || confirmation == passphrase)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        containerColor = colors.elevatedBar,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isBackup) Icons.Rounded.CloudUpload else Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    tint = colors.brightGreen
                )
                Text(
                    text = appString(
                        if (isBackup) R.string.chat_backup_title else R.string.chat_restore_title
                    ),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = appString(
                        if (isBackup) R.string.chat_backup_intro else R.string.chat_restore_intro
                    ),
                    color = colors.textSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                )

                if (isBackup) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = appString(R.string.chat_backup_include_media),
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = appString(R.string.chat_backup_include_media_note),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                        Switch(
                            checked = includeMedia,
                            onCheckedChange = { includeMedia = it },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = colors.brightGreen,
                                checkedThumbColor = colors.brightGreen.contrastingContentColor()
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    singleLine = true,
                    label = { Text(appString(R.string.chat_backup_passphrase)) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    )
                )

                if (isBackup) {
                    OutlinedTextField(
                        value = confirmation,
                        onValueChange = { confirmation = it },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                        singleLine = true,
                        label = { Text(appString(R.string.chat_backup_passphrase_confirm)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        )
                    )
                    Text(
                        text = appString(R.string.chat_backup_passphrase_warning),
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    )
                }

                status?.let {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.brightGreen
                        )
                        Text(text = it, color = colors.textSecondary, fontSize = 12.sp)
                    }
                }

                result?.let {
                    Text(text = it, color = colors.brightGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                error?.let {
                    Text(text = it, color = colors.antiDeleteRed, fontSize = 12.5.sp, lineHeight = 17.sp)
                }

                if (!isBackup && result != null) {
                    Text(
                        text = appString(R.string.chat_restore_restart_note),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isBackup) {
                        saveLauncher.launch(ChatBackupManager.suggestedFileName(System.currentTimeMillis()))
                    } else {
                        openLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                    }
                },
                enabled = canStart,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.brightGreen,
                    contentColor = colors.brightGreen.contrastingContentColor()
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = if (isBackup) Icons.Rounded.CloudUpload else Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = appString(
                        if (isBackup) R.string.chat_backup_choose_file else R.string.chat_restore_choose_file
                    ),
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(appString(R.string.chat_backup_close), color = colors.textSecondary)
            }
        }
    )
}
