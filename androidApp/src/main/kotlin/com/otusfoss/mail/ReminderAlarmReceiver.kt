package com.otusfoss.mail

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Hears the alarm of the next reminder and has [ReminderWorker] check at once. The check may ask the
 * server, which can take longer than the few seconds a receiver has.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) = ReminderWorker.runNow(context)
}

/**
 * Has the reminders checked within [WINDOW] after [at], in place of the alarm set before. It needs no
 * permission, unlike an exact alarm. Doze and battery saver still delay it.
 */
internal fun Context.setReminderAlarm(at: Instant) {
    val alarm =
        PendingIntent.getBroadcast(
            this,
            0,
            Intent(this, ReminderAlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    getSystemService(AlarmManager::class.java)
        .setWindow(AlarmManager.RTC_WAKEUP, at.toEpochMilliseconds(), WINDOW.inWholeMilliseconds, alarm)
}

/** The shortest window Android 12 and later keep to. */
private val WINDOW = 10.minutes
