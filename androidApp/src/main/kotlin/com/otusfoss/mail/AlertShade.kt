package com.otusfoss.mail

import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.NewMail

/**
 * The most message alerts in the shade at once. Android drops what an app posts past its own limit,
 * 25 on Android 11, without a word, and the account summaries count too.
 */
internal const val MOST_ALERTS = 20

/** How often, two milliseconds apart, [cancelNow] looks whether what it cancelled is gone. */
private const val CHECKS = 500

private const val EXTRA_KEPT = "com.otusfoss.mail.extra.KEPT"

/** The alert of one [mail]. That of a reminder or a code is [kept] while another can give way. */
internal data class MessageAlert(
    val mail: AlertedMail,
    val kept: Boolean,
)

internal val NewMail.alert get() = MessageAlert(AlertedMail(loginId, emailId), returned || code != null)

internal val AlertedMail.tag get() = "$loginId/$emailId"

/**
 * What the shade keeps of an alert. The ids stay whole, since a tag cannot tell where an id with a
 * slash in it starts.
 */
internal fun MessageAlert.extras() =
    Bundle().apply {
        putString(EXTRA_LOGIN_ID, mail.loginId)
        putString(EXTRA_EMAIL_ID, mail.emailId)
        putBoolean(EXTRA_KEPT, kept)
    }

/** The message alerts in the shade, which are those under [id], oldest mail first. */
internal fun NotificationManagerCompat.messageAlerts(id: Int): List<MessageAlert> =
    activeNotifications
        .filter { it.id == id }
        .sortedBy { it.notification.`when` }
        .mapNotNull { shown ->
            shown.alertedMail()?.let { MessageAlert(it, shown.notification.extras.getBoolean(EXTRA_KEPT)) }
        }

/** The mail of a message alert; one an earlier build posted names it only in its tag. */
private fun StatusBarNotification.alertedMail(): AlertedMail? {
    val loginId = notification.extras.getString(EXTRA_LOGIN_ID)
    val emailId = notification.extras.getString(EXTRA_EMAIL_ID)
    if (loginId != null && emailId != null) return AlertedMail(loginId, emailId)
    return tag?.let { AlertedMail(it.substringBeforeLast('/'), it.substringAfterLast('/')) }
}

/**
 * Cancels the alerts of [mail] under [id] and waits until they are gone, since Android counts a
 * cancelled alert toward its limit until it has removed it, a moment after the call.
 */
internal fun NotificationManagerCompat.cancelNow(
    mail: Set<AlertedMail>,
    id: Int,
) {
    mail.forEach { cancel(it.tag, id) }
    var checks = if (mail.isEmpty()) 0 else CHECKS
    while (checks-- > 0 && messageAlerts(id).any { it.mail in mail }) Thread.sleep(2)
}

/**
 * The mail whose alerts give way so that at most [MOST_ALERTS] show once [arriving], oldest first,
 * have posted beside these, also oldest first: the oldest of the account with the most, one at a
 * time, so a flooded account costs no other its alerts. [Kept][MessageAlert.kept] ones go last.
 */
internal fun List<MessageAlert>.overflow(arriving: List<MessageAlert>): Set<AlertedMail> {
    val again = arriving.map { it.mail }.toSet()
    val left = (filterNot { it.mail in again } + arriving).toMutableList()
    return buildSet {
        while (left.size > MOST_ALERTS) {
            val yielding = left.filterNot { it.kept }.ifEmpty { left }
            val fullest =
                yielding
                    .groupingBy { it.mail.loginId }
                    .eachCount()
                    .maxBy { it.value }
                    .key
            val oldest = yielding.first { it.mail.loginId == fullest }
            left -= oldest
            add(oldest.mail)
        }
    }
}
