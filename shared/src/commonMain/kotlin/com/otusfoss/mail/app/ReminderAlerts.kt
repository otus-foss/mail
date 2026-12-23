package com.otusfoss.mail.app

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.reminders.domain.MailLookup
import com.otusfoss.mail.core.reminders.domain.RemindedMails
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.reminders.domain.ReturnedMail
import com.otusfoss.mail.core.reminders.domain.awaited
import com.otusfoss.mail.core.reminders.domain.returnedLine
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.feature.notifications.domain.NewMailChecker
import kotlin.time.Clock
import kotlin.time.Instant

/** The mail a reminder is about, as alerts name it. */
internal val Reminder.alerted: AlertedMail get() = AlertedMail(loginId, emailId)

/** Shows [returned] like new mail. An alert that mail still has makes way, or the new one would stay silent. */
internal fun MailAlerts.show(returned: ReturnedMail) {
    clear(listOf(returned.reminder.alerted))
    show(listOf(returned.alert()))
}

/** The alert of mail that came back, at the time it did. Archive is no button for mail outside the inbox. */
private fun ReturnedMail.alert(): NewMail {
    val (title, text) = lines()
    return NewMail(
        reminder.loginId,
        reminder.emailId,
        title,
        text,
        mail.preview,
        receivedAt = reminder.at,
        recipients = ownSide(),
        mailboxRoles = if (mail.inInbox) mail.mailboxRoles else mail.mailboxRoles - MailboxRole.Archive,
        canSend = mail.canSend,
        draft = reminder.draft,
    )
}

/**
 * Who sent the mail and its subject, as for new mail. The user sent mail that got no reply, so its
 * alert says what its row says: the subject, then who did not reply.
 */
private fun ReturnedMail.lines(): Pair<String, String> {
    val line = reminder.reason.returnedLine
    return when {
        reminder.reason.awaited == null -> mail.sender?.shownName.orEmpty() to mail.subject
        mail.subject.isBlank() -> line to ""
        else -> mail.subject to line
    }
}

/** The addresses that can be the user's, whose preview setting the alert follows; null when not all are known. */
private fun ReturnedMail.ownSide(): List<String>? =
    if (reminder.reason.awaited == null) mail.recipients else listOfNotNull(mail.sender?.address)

/**
 * The due reminders the user has not opened, by the mail of their alert. One counts before its return
 * is saved, since its alert shows first.
 */
internal fun Map<MessageKey, Reminder>.alerting(now: Instant = Clock.System.now()): Map<AlertedMail, Reminder> =
    values
        .filter { it.back?.opened?.not() ?: (it.at <= now) }
        .associateBy { it.alerted }

/**
 * [checker] for all but the alerts of [reminders] not opened yet. Their mail is often read or filed
 * already, which for other mail means its alert is done. Theirs ends once [mails] says the mail was
 * deleted, or left the inbox it was in when it came back.
 */
internal class ReminderSparingChecker(
    private val checker: NewMailChecker,
    private val reminders: Reminders,
    private val mails: RemindedMails,
) : NewMailChecker {
    override suspend fun check(alerts: MailAlerts) {
        checker.check(alerts.ofOtherMail())
        clearFiled(alerts)
    }

    override suspend fun clearHandled(alerts: MailAlerts) {
        checker.clearHandled(alerts.ofOtherMail())
        clearFiled(alerts)
    }

    private suspend fun MailAlerts.ofOtherMail(): MailAlerts {
        reminders.load()
        val alerts = this
        return object : MailAlerts by alerts {
            // Asked anew each time, as a reminder can come back while the check runs.
            override fun showing(): Set<AlertedMail> =
                alerts.showing() -
                    reminders.all.value
                        .orEmpty()
                        .alerting()
                        .keys
        }
    }

    private suspend fun clearFiled(alerts: MailAlerts) {
        val showing = alerts.showing()
        val filed =
            reminders
                .load()
                .alerting()
                .filter { (mail, reminder) -> mail in showing && mails.find(reminder).isFiledSince(reminder) }
                .keys
        if (filed.isNotEmpty()) alerts.clear(filed.toList())
    }
}

private fun MailLookup.isFiledSince(reminder: Reminder): Boolean =
    when (this) {
        is MailLookup.Found -> reminder.back?.inInbox == true && !mail.inInbox
        MailLookup.Gone -> true
        MailLookup.Unknown -> false
    }
