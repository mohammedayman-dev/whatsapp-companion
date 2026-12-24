package com.wa.beastclient.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wa.beastclient.BuildConfig
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTextSize

/**
 * What he sees when the app closed on him instead of opening.
 *
 * A build that dies before drawing leaves nothing on screen and nothing to send, which is how a
 * startup crash turns into a week of guessing. This shows the exception as it was recorded, a
 * button that copies the whole report, and a retry that reopens the app.
 */
@Composable
fun StartupCrashScreen(
    report: String,
    onRetry: () -> Unit,
    onContinue: () -> Unit,
    copyText: String = report,
    stamp: CrashStamp? = null
) {
    val colors = LocalWaColors.current
    val context = LocalContext.current
    // The saved report can be from a build that is no longer installed, which is how a week-old
    // crash got mistaken for a fresh one. The build and the moment it was written lead the screen
    // and lead the copied text, so nobody has to read the stack to tell which crash this is.
    val runningBuild = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val stampLines = buildList {
        if (stamp != null) {
            add(appString(R.string.startup_crash_stamp_build, stamp.build))
            stamp.captured?.let { add(appString(R.string.startup_crash_stamp_captured, it)) }
            if (!stamp.build.contains(BuildConfig.VERSION_NAME)) {
                add(appString(R.string.startup_crash_stamp_running, runningBuild))
            }
        }
    }
    val copyPayload = if (stampLines.isEmpty()) copyText else stampLines.joinToString("\n") + "\n\n" + copyText
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.appSurface)
            .padding(horizontal = 22.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = appString(R.string.startup_crash_title),
                color = colors.textPrimary,
                fontSize = WuppTextSize.Headline,
                fontWeight = FontWeight.SemiBold
            )
            if (stampLines.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.elevatedBar, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    stampLines.forEachIndexed { index, line ->
                        Text(
                            text = line,
                            color = if (index == 0) colors.accentGreen else colors.textPrimary,
                            fontSize = if (index == 0) WuppTextSize.BodyLarge else WuppTextSize.Label,
                            fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
            Text(
                text = appString(R.string.startup_crash_body),
                color = colors.textSecondary,
                fontSize = WuppTextSize.Body
            )
            Text(
                text = report,
                color = colors.textPrimary,
                fontSize = WuppTextSize.Label,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .background(colors.elevatedBar, RoundedCornerShape(12.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        copyReport(context, copyPayload)
                        Toast.makeText(context, appString(R.string.startup_crash_copied), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen)
                ) {
                    Text(appString(R.string.startup_crash_copy), color = colors.appSurface)
                }
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.elevatedBar)
                ) {
                    Text(appString(R.string.startup_crash_retry), color = colors.textPrimary)
                }
                TextButton(onClick = onContinue) {
                    Text(appString(R.string.startup_crash_continue), color = colors.textSecondary)
                }
            }
        }
    }
}

private fun copyReport(context: Context, text: String) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("crash", text))
    }
}
