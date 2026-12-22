package com.otusfoss.mail

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.otusfoss.mail.feature.notifications.domain.NewMail
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** Whether codes end, which they do not while Find dates in mail is off. */
internal fun Context.codesEnd(): Boolean = AndroidMailBehaviorStore(this).read().read.findDates

/**
 * How long the code of this alert still works, zero or less once it has ended; null when it has no
 * end, as while codes do not [end][codesEnd].
 */
internal fun NewMail.codeTimeLeft(
    codesEnd: Boolean,
    now: Instant = Clock.System.now(),
): Duration? = codeExpiresAt?.takeIf { codesEnd }?.let { it - now }

/**
 * How long the alert about [mail] stays: until its code ends, after [left], when it has an end yet
 * to come. Otherwise it stays, and where it [mayReplace] an alert that had an end, it takes a timeout
 * that replaces that one's.
 */
internal fun NotificationCompat.Builder.staysFor(
    context: Context,
    mail: NewMail,
    left: Duration?,
    mayReplace: Boolean,
): NotificationCompat.Builder =
    when {
        left?.isPositive() == true -> goesAfter(context, mail, left)
        mayReplace && Build.VERSION.SDK_INT <= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> setTimeoutAfter(NEVER)
        else -> this
    }

/**
 * Takes the alert away after [left]. Android then says the alert is gone, as it does when the user
 * swipes it away, and [AlertActionReceiver] takes the account's summary with the last one. Android 7
 * has no timeout, so the alert stays there.
 */
private fun NotificationCompat.Builder.goesAfter(
    context: Context,
    mail: NewMail,
    left: Duration,
): NotificationCompat.Builder {
    val intent =
        Intent(context, AlertActionReceiver::class.java)
            .setAction(ALERT_GONE)
            .setData(alertUri(mail.loginId, mail.emailId, ALERT_GONE))
            .putMail(mail)
    val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    return setTimeoutAfter(left.inWholeMilliseconds.coerceAtLeast(1))
        .setDeleteIntent(PendingIntent.getBroadcast(context, 0, intent, flags))
}

/** The intent action that says an alert is gone. */
internal const val ALERT_GONE = "AlertGone"

/**
 * A timeout no alert lives to see. Up to Android 14 a timeout is a system alarm under the alert's
 * key, which stays when the alert is posted again without one and would take the new alert away. A
 * new timeout replaces that alarm.
 */
private val NEVER = 3650.days.inWholeMilliseconds
