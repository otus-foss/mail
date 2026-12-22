package com.otusfoss.mail.app

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.reminders.domain.ReturnedMail
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.feature.notifications.domain.NewMail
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
    fun aCodeThatCameBackIsOfferedWithItsEndFromTheMailsArrival() {
        alerts.show(ReturnedMail(reminder("m1", noon), codeMail()))

        val shown = alerts.shown.single()
        assertEquals("482913", shown.code)
        // Ten minutes after it arrived at 09:00, not after it came back at noon.
        assertEquals(Instant.parse("2026-10-19T09:11:00Z"), shown.codeExpiresAt)
    }

    @Test
    fun aDraftOrAListMailThatCameBackOffersNoCode() {
        alerts.show(ReturnedMail(reminder("m1", noon).copy(draft = true), codeMail()))
        alerts.show(ReturnedMail(reminder("m2", noon), codeMail().copy(fromList = true)))

        assertEquals(listOf(null, null), alerts.shown.map { it.code })
    }

    private fun codeMail() =
        remindedMail().copy(
            subject = "Sign in",
            preview = "Your code is 482913. It is valid for 10 minutes.",
            arrived = Instant.parse("2026-10-19T09:00:30Z"),
        )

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
