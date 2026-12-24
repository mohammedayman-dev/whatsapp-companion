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
    private const val BUILD_PREFIX = "App Version:"
    private const val CAPTURED_PREFIX = "Generated:"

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

    /**
     * Which build wrote the report on screen, and when it was written, taken from the report
     * itself rather than from the running app: the report can be days old and from a build that
     * is no longer installed, and that difference is the whole point of showing it.
     */
    fun stamp(context: Context): CrashStamp? {
        val source = AppLogManager.readCrashLog(context.applicationContext) ?: return null
        var build: String? = null
        var captured: String? = null
        source.lineSequence().take(24).forEach { line ->
            val text = line.trim()
            if (build == null && text.startsWith(BUILD_PREFIX)) {
                build = text.removePrefix(BUILD_PREFIX).trim().ifBlank { null }
            }
            if (captured == null && text.startsWith(CAPTURED_PREFIX)) {
                captured = text.removePrefix(CAPTURED_PREFIX).trim().ifBlank { null }
            }
        }
        val known = build ?: return null
        return CrashStamp(build = known, captured = captured)
    }

    fun dismiss(context: Context) {
        AppLogManager.dismissCrashNotice(context.applicationContext)
    }
}

/** The build that wrote a crash report and the moment it was written. */
data class CrashStamp(val build: String, val captured: String?)
