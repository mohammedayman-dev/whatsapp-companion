package com.wa.beastclient.ui.screens

import android.content.Context
import com.wa.beastclient.core.logging.AppLogManager

/**
 * What the app knows about the crash that closed it last time.
 *
 * The crash handler already writes the throwable to a file before the process dies. Until now
 * nothing read it back, so a build that closed on open left nothing on screen and nothing to
 * send. This turns that file into the few lines the crash screen shows.
 */
object StartupCrashReport {

    private const val HEAD_LINES = 12

    /** The last crash worth showing, or null when the app closed cleanly last time. */
    fun read(context: Context): String? {
        val app = context.applicationContext
        if (!AppLogManager.hasPendingCrashNotice(app)) return null
        val source = AppLogManager.readCrashLog(app)
        if (source.isNullOrBlank()) {
            return app.getString(com.wa.beastclient.R.string.startup_crash_unknown)
        }
        // The class and message are the two lines that say what happened; the full report is
        // behind the copy button, which is the part he can send.
        return source.lines().filter { it.isNotBlank() }.take(HEAD_LINES).joinToString("\n")
    }

    /** The whole report, for the copy button. */
    fun fullReport(context: Context): String {
        val app = context.applicationContext
        AppLogManager.readCrashLog(app)?.let { return it }
        return runCatching { AppLogManager.buildCombinedReportText(app) }.getOrDefault("")
    }

    fun dismiss(context: Context) {
        AppLogManager.dismissCrashNotice(context.applicationContext)
    }
}
