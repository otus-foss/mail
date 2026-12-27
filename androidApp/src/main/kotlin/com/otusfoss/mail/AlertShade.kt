package com.otusfoss.mail

import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.otusfoss.mail.feature.notifications.domain.AlertedMail

/**
 * The most message alerts in the shade at once. Android drops what an app posts past its own limit,
 * 25 on Android 11, without a word, and the account summaries count too.
 */
internal const val MOST_ALERTS = 20

internal val AlertedMail.tag get() = "$loginId/$emailId"

/** The ids of an alert's mail, kept whole, since a tag cannot tell where an id with a slash in it starts. */
internal fun AlertedMail.extras() =
    Bundle().apply {
        putString(EXTRA_LOGIN_ID, loginId)
        putString(EXTRA_EMAIL_ID, emailId)
    }

/** The mail of the message alerts in the shade, which are those under [id], oldest mail first. */
internal fun NotificationManagerCompat.messageAlerts(id: Int): List<AlertedMail> =
    activeNotifications
        .filter { it.id == id }
        .sortedBy { it.notification.`when` }
        .mapNotNull { it.alertedMail() }

/** The mail of a message alert; one an earlier build posted names it only in its tag. */
private fun StatusBarNotification.alertedMail(): AlertedMail? {
    val loginId = notification.extras.getString(EXTRA_LOGIN_ID)
    val emailId = notification.extras.getString(EXTRA_EMAIL_ID)
    if (loginId != null && emailId != null) return AlertedMail(loginId, emailId)
    return tag?.let { AlertedMail(it.substringBeforeLast('/'), it.substringAfterLast('/')) }
}

/**
 * The alerts that give way so that at most [MOST_ALERTS] show once [arriving], oldest first, have
 * posted beside these, also oldest first: the oldest of the account with the most, one at a time, so
 * a flooded account costs no other its alerts.
 */
internal fun List<AlertedMail>.overflow(arriving: List<AlertedMail>): Set<AlertedMail> {
    val kept = (filterNot { it in arriving } + arriving).toMutableList()
    return buildSet {
        while (kept.size > MOST_ALERTS) {
            val fullest =
                kept
                    .groupingBy { it.loginId }
                    .eachCount()
                    .maxBy { it.value }
                    .key
            val oldest = kept.first { it.loginId == fullest }
            kept -= oldest
            add(oldest)
        }
    }
}
