package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.domain.UnreadReply
import com.otusfoss.mail.core.settings.domain.ListOrder
import com.otusfoss.mail.core.settings.domain.MailListLayout
import com.otusfoss.mail.testing.ADA_INBOX
import com.otusfoss.mail.testing.DAY_FIRST
import com.otusfoss.mail.testing.mailMessage
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** The row of a conversation on top of the Inbox for a reply the user has yet to read. */
class RepliedRowTest {
    private val reply =
        UnreadReply(MailSender("Martin Keller", "martin@example.org"), Instant.parse("2026-10-18T10:00:00Z"))
    private val mail =
        mailMessage("m1", location = ADA_INBOX, emailId = "m1").let {
            it.copy(
                subject = "Budget",
                preview = "Looks good",
                attributes = it.attributes.copy(unread = true, answered = true),
                placedBy = RowPlacement(LocalDateTime(2026, 10, 18, 10, 0), reply = reply),
            )
        }

    @Test
    fun theReplyStandsInPlaceOfThePeopleWithTheReplySymbol() {
        assertEquals(listOf("Budget", REPLIED), lines(mail))
        assertEquals(listOf(REPLIED, "Budget"), lines(mail, MailListLayout(order = ListOrder.SenderFirst)))
        assertNotNull(row(mail).text.second.icon)
        assertNotNull(row(mail, MailListLayout(order = ListOrder.SenderFirst)).text.first.icon)
    }

    @Test
    fun aListWithoutSendersSaysItBeforeThePreview() {
        val layout = MailListLayout(showSender = false)

        assertEquals(listOf("Budget", "$REPLIED · Looks good"), lines(mail, layout))
        assertNotNull(row(mail, layout).text.second.icon)
    }

    @Test
    fun aRowInItsOwnPlaceHasNoReplyLine() {
        val plain = mail.copy(placedBy = null)

        assertNull(row(plain).text.second.icon)
        assertNull(row(plain, MailListLayout(showSender = false)).text.second.icon)
    }

    @Test
    fun accessibilityServicesHearWhoRepliedAndNotAnEarlierAnswer() {
        val spoken = row(mail).text.description

        assertTrue("$REPLIED." in spoken, spoken)
        assertEquals(1, spoken.split("Martin Keller").size - 1, spoken)
        assertTrue("Answered" !in spoken, spoken)
    }

    private fun lines(
        message: MailMessage,
        layout: MailListLayout = MailListLayout(),
    ) = row(message, layout).text.let { listOf(it.first.text, it.second.text) }

    private fun row(
        message: MailMessage,
        layout: MailListLayout = MailListLayout(),
    ) = conversationRow(message, RowLook(layout), DAY_FIRST, LocalDate(2026, 10, 18), mixed = false)

    private companion object {
        const val REPLIED = "Martin Keller replied"
    }
}
