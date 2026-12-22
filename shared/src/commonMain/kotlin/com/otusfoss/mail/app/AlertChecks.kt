package com.otusfoss.mail.app

import com.otusfoss.mail.feature.notifications.data.JmapNewMailChecker
import com.otusfoss.mail.feature.notifications.data.clearChanged
import com.otusfoss.mail.feature.notifications.domain.NewMailChecker
import kotlinx.serialization.json.JsonObject

/**
 * Finds mail that arrived since the last check, for notifications, on a platform that keeps their
 * state. The alerts of reminders stay while their mail is only read. While [findDates], the alert
 * of a one-time code goes when its code ends.
 */
fun MailServices.newMail(findDates: () -> Boolean = { false }): NewMailChecker =
    reminders.sparing(
        JmapNewMailChecker(
            connections,
            mailboxes,
            checkNotNull(stores.alerts.mailStates),
            phoneAlertRules(rules),
            findDates = findDates,
        ),
    )

/** Ends the alerts of mail whose read or move the server just took, without asking it again. */
internal suspend fun MailServices.endAlerts(
    loginId: String,
    patches: Map<String, JsonObject>,
) {
    host.alerts?.clearChanged(loginId, patches, mailboxes, staysRead = reminders.alerting())
}

/** Clears the alerts of mail read, moved, or deleted since they were posted, where alerts show. */
internal suspend fun MailServices.clearHandledAlerts() {
    val alerts = host.alerts ?: return
    newMail().clearHandled(alerts)
}
