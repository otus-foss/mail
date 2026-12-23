package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.settings.domain.ListOrder
import com.otusfoss.mail.core.settings.domain.MailListLayout
import com.otusfoss.mail.testing.ADA_INBOX
import com.otusfoss.mail.testing.DAY_FIRST
import com.otusfoss.mail.testing.MARA
import com.otusfoss.mail.testing.mailMessage
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The row of a sent mail that came back because nobody replied. */
class ReturnedRowsTest {
    private val mail =
        mailMessage("m1", location = ADA_INBOX.copy(mailboxRole = MailboxRole.Sent), emailId = "m1").let {
            it.copy(
                subject = "Budget",
                preview = "Here it is",
                attributes = it.attributes.copy(unread = false),
                returnedLine = NO_REPLY,
                awaited = MARA,
            )
        }

    @Test
    fun theLineStandsInPlaceOfThePeople() {
        assertEquals(listOf("Budget", NO_REPLY), lines(mail))
        assertEquals(listOf(NO_REPLY, "Budget"), lines(mail, MailListLayout(order = ListOrder.SenderFirst)))
    }

    @Test
    fun aListWithoutSendersSaysItBeforeThePreview() =
        assertEquals(listOf("Budget", "$NO_REPLY · Here it is"), lines(mail, MailListLayout(showSender = false)))

    @Test
    fun itStandsOutUntilItIsOpened() {
        assertFalse(row(mail).read)
        assertTrue(row(mail.copy(returnedLine = null)).read)
    }

    @Test
    fun accessibilityServicesHearThePersonOnce() {
        val spoken = row(mail).text.description
        assertTrue(NO_REPLY in spoken, spoken)
        assertEquals(1, spoken.split(MARA.name).size - 1, spoken)
    }

    @Test
    fun anAskedReminderKeepsThePeople() {
        val asked = mail.copy(returnedLine = "Reminder", awaited = null)
        assertTrue(lines(asked).last().startsWith("Reminder · "))
    }

    private fun lines(
        message: MailMessage,
        layout: MailListLayout = MailListLayout(),
    ) = row(message, layout).text.let { text ->
        listOf(text.first, text.second).map { line -> line.parts.joinToString("") { it.text } }
    }

    private fun row(
        message: MailMessage,
        layout: MailListLayout = MailListLayout(),
    ) = conversationRows(listOf(message), RowLook(layout), DAY_FIRST, LocalDate(2026, 10, 18)).getValue(message.id)

    private companion object {
        const val NO_REPLY = "No reply from Mara König"
    }
}
