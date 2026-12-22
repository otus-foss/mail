package com.otusfoss.mail.app

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReturnedMail
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.feature.notifications.domain.NewMailChecker

/** The mail a reminder is about, as alerts name it. */
internal val Reminder.alerted: AlertedMail get() = AlertedMail(loginId, emailId)

/** Shows [returned] like new mail. An alert that mail still has makes way, or the new one would stay silent. */
internal fun MailAlerts.show(returned: ReturnedMail) {
    clear(listOf(returned.reminder.alerted))
    show(listOf(returned.alert()))
}

/** The alert of mail that came back, at the time it did. Archive is no button for mail outside the inbox. */
private fun ReturnedMail.alert(): NewMail =
    NewMail(
        reminder.loginId,
        reminder.emailId,
        mail.sender?.shownName.orEmpty(),
        mail.subject,
        mail.preview,
        receivedAt = reminder.at,
        recipients = mail.recipients,
        mailboxRoles = if (mail.inInbox) mail.mailboxRoles else mail.mailboxRoles - MailboxRole.Archive,
        canSend = mail.canSend,
        draft = reminder.draft,
    )

/**
 * This check without a look at the alerts of [reminders] the user has not opened. Their mail is
 * often read or outside the inbox already, which for other mail means its alert is done.
 */
internal fun NewMailChecker.sparing(reminders: suspend () -> Collection<Reminder>): NewMailChecker =
    NewMailChecker { alerts ->
        val unopened =
            reminders()
                .filter { it.back?.opened == false }
                .map { it.alerted }
                .toSet()
        check(
            object : MailAlerts by alerts {
                override fun showing(): Set<AlertedMail> = alerts.showing() - unopened
            },
        )
    }
