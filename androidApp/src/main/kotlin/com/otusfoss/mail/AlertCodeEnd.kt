package com.otusfoss.mail

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.otusfoss.mail.feature.notifications.domain.NewMail
import kotlin.time.Clock
import kotlin.time.Duration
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
 * Takes the alert about [mail] away when its code ends, after [left]; nothing for an alert without
 * an end or one already past it. Android then says the alert is gone, as it does when the user
 * swipes it away, and [AlertActionReceiver] takes the account's summary with the last one. Android 7
 * has no timeout, so the alert stays there.
 */
internal fun NotificationCompat.Builder.goesWithCode(
    context: Context,
    mail: NewMail,
    left: Duration?,
): NotificationCompat.Builder {
    if (left == null || !left.isPositive()) return this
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
