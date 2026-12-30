package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.feature.read.domain.FailedDelivery
import com.otusfoss.mail.testing.mailMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the failed delivery item says. */
class ReadLineTextTest {
    private val sent = mailMessage("m").copy(to = listOf(MailSender("Anna Berg", "anna@example.org")))
    private val anna = FailedDelivery("Anna@example.org", reply = null)
    private val other = FailedDelivery("bo@example.org", reply = null)

    @Test
    fun oneFailedDeliveryNamesThePerson() {
        assertEquals("Not delivered to Anna Berg", failedTitle(sent, listOf(anna)))
        assertEquals("Not delivered to bo@example.org", failedTitle(sent, listOf(other)))
    }

    @Test
    fun severalFailedDeliveriesNameTheFirstByFirstNameAndCountTheRest() {
        assertEquals("Not delivered to Anna and 1 other", failedTitle(sent, listOf(anna, other)))
        assertEquals("Not delivered to Anna and 2 others", failedTitle(sent, listOf(anna, other, other)))
        assertEquals("Not delivered to bo@example.org and 1 other", failedTitle(sent, listOf(other, anna)))
    }

    @Test
    fun theReasonLeavesOutTheReplyCodes() {
        assertEquals("Mailbox full", shortReason("552 5.2.2 Mailbox full"))
        assertEquals("User unknown", shortReason("550-5.1.1 User unknown\n550 5.1.1 Check the address"))
        assertEquals("No such user", shortReason("550 No such user"))
        assertEquals("Connection timed out", shortReason("Connection timed out"))
    }

    @Test
    fun aReplyOfOnlyCodesHasNoReason() = assertNull(shortReason("550 5.1.1"))
}
