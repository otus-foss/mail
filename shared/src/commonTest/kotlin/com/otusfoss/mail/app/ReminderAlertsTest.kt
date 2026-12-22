package com.otusfoss.mail.app

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.reminders.domain.ReturnedMail
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.testing.ADA
import com.otusfoss.mail.testing.MARA
import com.otusfoss.mail.testing.noReplyReminder
import com.otusfoss.mail.testing.remindedMail
import com.otusfoss.mail.testing.reminder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class ReminderAlertsTest {
    private val noon = Instant.parse("2026-10-19T12:00:00Z")
    private val alerts = RecordedAlerts()
    private val roles = setOf(MailboxRole.Inbox, MailboxRole.Archive, MailboxRole.Trash)

    @Test
    fun mailThatCameBackAlertsAgainWithItsReminderTime() {
        val lunch = remindedMail().copy(mailboxRoles = roles, canSend = true)
        alerts.show(ReturnedMail(reminder("m1", noon), lunch))
        assertEquals(listOf("clear m1", "show m1"), alerts.calls)
        val shown = alerts.shown.single()
        assertEquals(listOf("Lunch", "Are you free?"), listOf(shown.subject, shown.preview))
        assertEquals(noon, shown.receivedAt)
        assertEquals(roles, shown.mailboxRoles)
    }

    @Test
    fun filedMailOffersNoArchiveButton() {
        alerts.show(ReturnedMail(reminder("m1", noon), remindedMail(inInbox = false).copy(mailboxRoles = roles)))
        assertEquals(roles - MailboxRole.Archive, alerts.shown.single().mailboxRoles)
    }

    @Test
    fun mailWithoutAReplySaysWhoDidNotReplyAndNeverNamesTheUser() {
        val sent = remindedMail(sender = ADA, inInbox = false).copy(recipients = listOf(MARA.address))
        alerts.show(ReturnedMail(noReplyReminder("m1", noon), sent))
        val shown = alerts.shown.single()
        assertEquals(listOf("Lunch", "No reply from Mara König"), listOf(shown.sender, shown.subject))
        assertEquals(listOf(ADA.address), shown.recipients, "The preview setting is that of the user's address")
    }

    @Test
    fun mailWithoutASubjectStillSaysWhoDidNotReply() {
        alerts.show(ReturnedMail(noReplyReminder("m1", noon), remindedMail(sender = ADA).copy(subject = "")))
        val shown = alerts.shown.single()
        assertEquals(listOf("No reply from Mara König", ""), listOf(shown.sender, shown.subject))
    }

    private class RecordedAlerts : MailAlerts {
        val calls = mutableListOf<String>()
        val shown = mutableListOf<NewMail>()

        override fun showing(): Set<AlertedMail> = emptySet()

        override fun show(mail: List<NewMail>) {
            shown += mail
            calls += mail.map { "show ${it.emailId}" }
        }

        override fun clear(mail: List<AlertedMail>) {
            calls += mail.map { "clear ${it.emailId}" }
        }
    }
}
