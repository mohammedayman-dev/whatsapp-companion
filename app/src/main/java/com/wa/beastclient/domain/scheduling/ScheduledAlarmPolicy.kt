package com.wa.beastclient.domain.scheduling

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Whether the phone will let a scheduled message go out on the minute it was given.
 *
 * Android 12 made exact alarms something an app has to be allowed to set, and Android 14 refuses
 * that permission by default to an app that is not an alarm clock or a calendar. When it is
 * refused the alarm is still set, just inexactly: the message leaves near its time, not at it.
 * So the app asks for the permission at the moment someone schedules a message, and the list says
 * plainly which messages might be late instead of calling them exact.
 */
object ScheduledAlarmPolicy {

    /** True when an alarm set for a chosen minute will land on that minute. */
    fun canUseExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return runCatching { manager.canScheduleExactAlarms() }.getOrDefault(false)
    }

    /** The system screen where exact alarms are allowed for this app. */
    fun exactAlarmSettingsIntent(packageName: String): Intent =
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            .setData(Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
