package com.wa.beastclient.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.wa.beastclient.R
import com.wa.beastclient.domain.scheduling.ScheduledAlarmPolicy

/**
 * Shown right after a message is scheduled on a phone that will not let the app set exact alarms.
 * Staying quiet would mean the message quietly leaves a few minutes late, so the dialog says what
 * refusing costs and its button goes straight to the screen that fixes it.
 */
@Composable
fun ScheduledExactAlarmDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.scheduled_exact_alarm_title)) },
        text = { Text(stringResource(R.string.scheduled_exact_alarm_body)) },
        confirmButton = {
            TextButton(
                onClick = {
                    runCatching {
                        context.startActivity(
                            ScheduledAlarmPolicy.exactAlarmSettingsIntent(context.packageName)
                        )
                    }
                    onDismiss()
                }
            ) {
                Text(stringResource(R.string.scheduled_exact_alarm_open_settings))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
