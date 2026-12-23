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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private const val NAMES_NO_TIME = "Your code is 482913."

class ReminderAlertsTest {
    private val noon = Instant.parse("2026-10-19T12:00:00Z")
    private val alerts = RecordedAlerts()
    private val roles = setOf(MailboxRole.Inbox, MailboxRole.Archive, MailboxRole.Trash)

    @Test
    fun mailThatCameBackAlertsAgainWithItsReminderTime() {
        val lunch = remindedMail().copy(mailboxRoles = roles, canSend = true)
        show(ReturnedMail(reminder("m1", noon), lunch))
        assertEquals(listOf("clear m1", "show m1"), alerts.calls)
        val shown = alerts.shown.single()
        assertEquals(listOf("Lunch", "Are you free?"), listOf(shown.subject, shown.preview))
        assertEquals(noon, shown.receivedAt)
        assertEquals(roles, shown.mailboxRoles)
    }

    @Test
    fun filedMailOffersNoArchiveButton() {
        show(ReturnedMail(reminder("m1", noon), remindedMail(inInbox = false).copy(mailboxRoles = roles)))
        assertEquals(roles - MailboxRole.Archive, alerts.shown.single().mailboxRoles)
    }

    @Test
    fun aCodeThatCameBackIsOfferedWithItsEndFromTheMailsArrival() {
        show(ReturnedMail(reminder("m1", noon), codeMail()))

        val shown = alerts.shown.single()
        assertEquals("482913", shown.code)
        // Ten minutes after it arrived at 09:00, not after it came back at noon.
        assertEquals(Instant.parse("2026-10-19T09:11:00Z"), shown.codeExpiresAt)
    }

    @Test
    fun aDraftOrAListMailThatCameBackOffersNoCode() {
        show(ReturnedMail(reminder("m1", noon).copy(draft = true), codeMail()))
        show(ReturnedMail(reminder("m2", noon), codeMail().copy(fromList = true)))

        assertEquals(listOf(null, null), alerts.shown.map { it.code })
    }

    @Test
    fun aCodeThatNamesNoEndIsOfferedForADayFromItsArrival() {
        show(ReturnedMail(reminder("m1", noon), codeMail(NAMES_NO_TIME, noon - 9.days)))
        show(ReturnedMail(reminder("m2", noon), codeMail(NAMES_NO_TIME, noon - 23.hours)))

        // Both give the code; the first is over, so posting it offers no copy.
        assertEquals(listOf("482913", "482913"), alerts.shown.map { it.code })
        assertEquals(listOf(noon - 8.days, null), alerts.shown.map { it.codeExpiresAt })
    }

    @Test
    fun theSavedRecordsLifetimeEndsACodeWhosePreviewNamesNone() {
        show(ReturnedMail(reminder("m1", noon), codeMail(NAMES_NO_TIME, noon - 5.minutes)), recorded = 10.minutes)

        assertEquals(noon + 6.minutes, alerts.shown.single().codeExpiresAt)
    }

    @Test
    fun whileFindDatesInMailIsOffACodeHasNoEndHoweverOld() {
        val old = codeMail(arrived = noon - 9.days)

        show(ReturnedMail(reminder("m1", noon), old), findDates = false, recorded = 10.minutes)

        assertEquals("482913", alerts.shown.single().code)
        assertNull(alerts.shown.single().codeExpiresAt)
    }

    @Test
    fun theAlertKnowsWhoTheMailWasSentToAndWhetherThatIsAll() {
        val mail = remindedMail().copy(recipients = listOf("ada@example.org"), recipientsPartial = true)

        show(ReturnedMail(reminder("m1", noon), mail))

        val shown = alerts.shown.single()
        assertEquals(listOf("ada@example.org"), shown.recipients)
        assertTrue(shown.recipientsPartial)
    }

    private fun show(
        returned: ReturnedMail,
        findDates: Boolean = true,
        recorded: Duration? = null,
    ) = alerts.show(returned, findDates, recorded, now = noon)

    private fun codeMail(
        preview: String = "Your code is 482913. It is valid for 10 minutes.",
        arrived: Instant = Instant.parse("2026-10-19T09:00:30Z"),
    ) = remindedMail().copy(subject = "Sign in", preview = preview, arrived = arrived)

    @Test
    fun mailWithoutAReplySaysWhoDidNotReplyAndNeverNamesTheUser() {
        val sent = remindedMail(sender = ADA, inInbox = false).copy(recipients = listOf(MARA.address))
        show(ReturnedMail(noReplyReminder("m1", noon), sent))
        val shown = alerts.shown.single()
        assertEquals(listOf("Lunch", "No reply from Mara König"), listOf(shown.sender, shown.subject))
        assertEquals(listOf(ADA.address), shown.recipients, "The preview setting is that of the user's address")
    }

    @Test
    fun mailWithoutASubjectStillSaysWhoDidNotReply() {
        show(ReturnedMail(noReplyReminder("m1", noon), remindedMail(sender = ADA).copy(subject = "")))
        val shown = alerts.shown.single()
        assertEquals(listOf("No reply from Mara König", ""), listOf(shown.sender, shown.subject))
    }

    @Test
    fun aCodeTheUserWroteIsNotOfferedWhenNobodyReplied() {
        show(ReturnedMail(noReplyReminder("m1", noon), codeMail().copy(sender = ADA)))
        assertNull(alerts.shown.single().code)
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
