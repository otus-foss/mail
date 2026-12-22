package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.messages.domain.listing
import com.otusfoss.mail.feature.inbox.presentation.components.openedRow
import com.otusfoss.mail.testing.GRACE
import com.otusfoss.mail.testing.mailMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MessageListingTest {
    private fun row(
        id: String,
        login: String,
        emailId: String,
        members: List<String> = emptyList(),
    ) = mailMessage(
        id,
        subject = "Order",
        location = MailLocation("Inbox", login, login, mailboxRole = MailboxRole.Inbox),
        emailId = emailId,
    ).copy(conversation = members.takeIf { it.isNotEmpty() }?.let(::thread))

    private fun thread(members: List<String>) =
        MailConversation(
            threadId = "t-${members.first()}",
            messageCount = members.size,
            last = ThreadEmail(GRACE, emptyList(), ReceivedAt("2026-10-04", "09:30")),
            senders = listOf(GRACE),
            answered = false,
            members = members.map { ThreadMember(it, setOf("inbox")) },
        )

    private val rows =
        listOf(
            row("ada/m1", "ada", "m1"),
            row("ada/m3", "ada", "m3", members = listOf("m3", "m2")),
            row("bob/m1", "bob", "m1"),
        )

    @Test
    fun theRowOfTheEmailInItsLoginIsFound() {
        assertEquals("bob/m1", rows.listing("bob", "m1")?.id)
        assertEquals("ada/m1", rows.listing("ada", "m1")?.id)
    }

    @Test
    fun anEmailInsideAConversationFindsTheConversation() {
        assertEquals("ada/m3", rows.listing("ada", "m2")?.id)
    }

    @Test
    fun aReplyLeavesTheOpenMessageAsItWasRead() {
        val read = row("ada/m2", "ada", "m2")
        assertEquals(read, rows.openedRow(listOf("ada/m2"), last = read))
        assertNull(rows.filterNot { it.id == "ada/m3" }.openedRow(listOf("ada/m2"), last = read))
        assertNull(rows.openedRow(emptyList(), last = read))
    }

    @Test
    fun aMissingEmailOrLoginFindsNothing() {
        assertNull(rows.listing("ada", "m9"))
        assertNull(rows.listing("cy", "m1"))
    }
}
