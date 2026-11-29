package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.core.messages.domain.hasFlag
import com.otusfoss.mail.core.messages.domain.withFlag
import com.otusfoss.mail.testing.mailMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessageFlagTest {
    private val message =
        mailMessage(
            "ada/m1",
            subject = "Order",
            location = MailLocation("Inbox", "Ada", mailboxRole = MailboxRole.Inbox),
        ).copy(attributes = MailAttributes(unread = true, attachments = listOf("receipt.pdf")))

    @Test
    fun readIsTheOppositeOfUnread() {
        assertFalse(message.hasFlag(MessageFlag.Read))
        val read = message.withFlag(MessageFlag.Read, on = true)
        assertTrue(read.hasFlag(MessageFlag.Read))
        assertFalse(read.attributes.unread)
    }

    @Test
    fun aMarkChangesNothingElse() {
        val flagged = message.withFlag(MessageFlag.Flagged, on = true)
        assertTrue(flagged.hasFlag(MessageFlag.Flagged))
        assertEquals(message, flagged.withFlag(MessageFlag.Flagged, on = false))
        assertEquals(message.attributes.attachments, flagged.attributes.attachments)
    }
}
