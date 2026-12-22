package com.otusfoss.mail.app

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.reminders.domain.ReminderReturn
import com.otusfoss.mail.core.reminders.domain.ReturnedMail
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.feature.notifications.domain.NewMailChecker
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.remindedMail
import com.otusfoss.mail.testing.reminder
import kotlinx.coroutines.test.runTest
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
    fun aNewMailCheckLeavesUnopenedRemindersAlone() =
        runTest {
            val back = ReminderReturn(noon.toEpochMilliseconds(), inInbox = true)
            val all =
                listOf(
                    reminder("m1", noon).copy(back = back),
                    reminder("m2", noon).copy(back = back.copy(opened = true)),
                )
            alerts.showing = setOf("m1", "m2", "m3").map { AlertedMail(ADA_LOGIN.id, it) }.toSet()
            NewMailChecker { it.clear(it.showing().toList()) }.sparing { all }.check(alerts)
            assertEquals(listOf("clear m2", "clear m3"), alerts.calls)
        }

    private class RecordedAlerts : MailAlerts {
        val calls = mutableListOf<String>()
        val shown = mutableListOf<NewMail>()
        var showing = emptySet<AlertedMail>()

        override fun showing(): Set<AlertedMail> = showing

        override fun show(mail: List<NewMail>) {
            shown += mail
            calls += mail.map { "show ${it.emailId}" }
        }

        override fun clear(mail: List<AlertedMail>) {
            calls += mail.map { "clear ${it.emailId}" }
        }
    }
}
