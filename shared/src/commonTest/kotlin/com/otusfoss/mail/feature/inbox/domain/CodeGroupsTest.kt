package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.codes.domain.previewCode
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.memberMailboxes
import com.otusfoss.mail.feature.inbox.presentation.components.openedRow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class CodeGroupsTest {
    private val start = Instant.parse("2026-12-22T14:00:00Z")
    private val original =
        MailMessage(
            id = "a/first",
            emailId = "first",
            sender = MailSender("Bank", "login@bank.example", brandDomain = "bank.example"),
            to = listOf(MailSender("Ruby", "ruby@example.org")),
            subject = "Your sign-in code",
            preview = "Your sign-in code is 482 913.",
            body = "",
            received = ReceivedAt("2026-12-22", "14:00"),
            arrived = start,
            location = MailLocation("Inbox", "Ruby", "a", mailboxRole = MailboxRole.Inbox),
            attributes = MailAttributes(unread = true),
        )
    private val retry =
        original.copy(
            id = "a/retry",
            emailId = "retry",
            received = ReceivedAt("2026-12-22", "14:10"),
            arrived = start + 600.seconds,
            attributes = MailAttributes(flagged = true),
        )

    @Test
    fun oneCountedRowKeepsTheCodeAndBothOriginals() {
        val rows = listOf(original, retry).groupRepeatedCodes()
        val row = rows.single()
        assertEquals(retry.id, row.id)
        assertEquals(2, row.conversation?.messageCount)
        assertTrue(row.conversation?.shipmentPages?.isEmpty() == true)
        assertEquals(listOf(retry, original), row.localPages)
        assertEquals(setOf("first", "retry"), row.memberMailboxes.keys)
        assertEquals(original, rows.openedRow(listOf(original.id)))
        assertTrue(row.attributes.unread && row.attributes.flagged)
        assertTrue(row.previewCode() != null)
        assertEquals(retry.previewCode(), row.previewCode())
        assertEquals(rows, listOf(retry, original).groupRepeatedCodes())
    }

    @Test
    fun changedCodeInSubjectAndPreviewKeepsTheNewestCode() {
        fun delivery(
            message: MailMessage,
            code: String,
        ) = message.copy(
            subject = "Your verification code is $code",
            preview = "Your verification code is $code. This is a test email for Otus Mail. No sign-in was requested.",
            received = ReceivedAt("2026-12-28", "02:26"),
            arrived = if (message == retry) start + 1.seconds else start,
        )
        val older = delivery(original, "296473")
        val newer = delivery(retry, "735184")
        val row = listOf(older, newer).groupRepeatedCodes().single()
        assertEquals("735184", row.previewCode()?.value)
        assertEquals(listOf(newer, older), row.localPages)
        assertEquals(listOf(row), listOf(newer, older).groupRepeatedCodes())
    }

    @Test
    fun onlyTheIdentifiedCodeCanChange() {
        val newer = retry.copy(preview = "Your sign-in code is 482 914.")
        assertEquals(newer.id, listOf(original, newer).groupRepeatedCodes().single().id)
        val first = original.copy(preview = "Your sign-in code is 482 913. Account 1234.")
        val second = newer.copy(preview = "Your sign-in code is 482 914. Account 5678.")
        assertSeparate(first, second)
        assertSeparate(original, newer.copy(preview = "Your sign-in code is missing."))
        assertSeparate(original, newer.copy(arrived = start + 601.seconds))
    }

    @Test
    fun theWindowDoesNotSlideWithEachRetry() {
        val last = retry.copy(id = "a/last", emailId = "last", arrived = start + 601.seconds)
        val rows = listOf(original, retry, last).groupRepeatedCodes()
        assertEquals(original, rows.first())
        assertEquals(listOf(last, retry), rows.last().localPages)
        assertSeparate(original, last)
    }

    @Test
    fun differentDeliveriesAndUnverifiedMailStaySeparate() {
        listOf(
            retry.copy(sender = retry.sender.copy(address = "other@bank.example")),
            retry.copy(sender = retry.sender.copy(brandDomain = null)),
            retry.copy(location = retry.location.copy(accountId = "b")),
            retry.copy(location = retry.location.copy(mailboxRole = MailboxRole.Sent)),
            retry.copy(to = listOf(MailSender("Ruby", "ruby+work@example.org"))),
            retry.copy(to = emptyList()),
            retry.copy(arrived = null),
            retry.copy(attributes = MailAttributes(hasAttachment = true)),
            retry.copy(attributes = MailAttributes(invite = true)),
            retry.copy(attributes = MailAttributes(draft = true)),
            retry.copy(attributes = MailAttributes(answered = true)),
            retry.copy(attributes = MailAttributes(forwarded = true)),
            retry.copy(preview = "Your sign-in code is 482 914. Payment #2836."),
            retry.copy(preview = "Your sign-in code is 482 914. Your other code is 837294."),
            retry.copy(subject = "Confirm a payment"),
            retry.copy(preview = "Your sign-in code is 482 913. Confirm payment."),
        ).forEach { assertSeparate(original, it) }
    }

    @Test
    fun repeatedOrdinaryMailAndExistingGroupsStaySeparate() {
        assertSeparate(
            original.copy(subject = "Welcome", preview = "Please read"),
            retry.copy(subject = "Welcome", preview = "Please read"),
        )
        val row = listOf(original, retry).groupRepeatedCodes().single()
        assertSeparate(row, original)
    }

    private fun assertSeparate(
        first: MailMessage,
        second: MailMessage,
    ) {
        val messages = listOf(first, second)
        assertEquals(messages, messages.groupRepeatedCodes())
    }
}
