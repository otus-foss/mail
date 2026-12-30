package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.testing.ADA_INBOX
import com.otusfoss.mail.testing.DAY_FIRST
import com.otusfoss.mail.testing.mailMessage
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** How a row of the Scheduled folder says when its mail goes out. */
class ScheduledRowTest {
    @Test
    fun theRowNamesTheDayAndTheTime() {
        assertEquals("Today, 18:00", date("2026-10-30"))
        assertEquals("Mon 2 Nov, 18:00", date("2026-11-02"))
    }

    @Test
    fun mailFromAnotherAppKeepsTheDayItWasWritten() = assertEquals("12 Oct", date("2026-10-12"))

    @Test
    fun mailInAnotherFolderNamesOneOfThem() = assertEquals("18:00", date("2026-10-30", MailboxRole.Sent))

    private fun date(
        day: String,
        role: MailboxRole = MailboxRole.Scheduled,
    ): String {
        val mail = mailMessage("m1", location = ADA_INBOX.copy(mailboxRole = role))
        val row = mail.copy(received = ReceivedAt(day, "18:00"))
        return conversationRow(row, RowLook(), DAY_FIRST, LocalDate(2026, 10, 30), mixed = false).text.trailing
    }
}
