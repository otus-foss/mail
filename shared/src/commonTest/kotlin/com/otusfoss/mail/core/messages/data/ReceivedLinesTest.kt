package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.domain.MailLocation
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReceivedLinesTest {
    // The lines a Stalwart 1.2.2 wrote, with its Received field turned on for submitted mail.
    private val outside =
        " from relay.shop.example (unknown [127.0.0.1])\r\n\tby mail.example.org (Stalwart SMTP) with ESMTP id " +
            "4D5BF4B46A00000;\r\n\tSun, 27 Dec 2026 21:40:22 +0000"
    private val submission =
        " from laptop.invalid (unknown [127.0.0.1])\r\n\tby mail.example.org (Stalwart SMTP) with ESMTPA id " +
            "4D5BF4B4DC00200;\r\n\tSun, 27 Dec 2026 21:40:22 +0000"
    private val overJmap =
        " from localhost (unknown [127.0.0.1])\r\n\t(using  with cipher )\r\n\tby localhost (Stalwart SMTP) " +
            "with ESMTPSA id 4D5BF4B56800400;\r\n\tSun, 27 Dec 2026 21:40:22 +0000"

    private fun submitted(vararg lines: String) = submittedBySignIn(lines.toList(), "example.org")

    private fun claiming(
        vararg lines: String,
        result: String = "pass",
    ) = EmailObject(
        id = "e1",
        receivedAt = "2026-12-27T21:40:22Z",
        from = listOf(EmailAddress(email = "service@bank.example")),
        authenticationResults = listOf(" mail.example.org; dmarc=$result header.from=bank.example"),
        receivedFields = lines.toList(),
    )

    private fun EmailObject.sender() =
        toMessage(MailLocation("Inbox", "Ada", "ada"), TimeZone.UTC, "example.org").sender

    @Test
    fun aMailAnotherUserSubmittedIsNotVerifiedByAResultItCarries() {
        for (line in listOf(submission, overJmap)) {
            val email = claiming(line)

            assertNull(email.verifiedDomain("example.org"), line)
            assertNull(email.sender().brandDomain, line)
        }
    }

    @Test
    fun aResultInASubmittedMailIsNoFailedCheckEither() {
        assertTrue(claiming(outside, result = "fail").sender().failedCheck)
        assertFalse(claiming(submission, result = "fail").sender().failedCheck)
    }

    @Test
    fun aMailFromOutsideKeepsItsVerdict() {
        assertFalse(submitted(outside))
        assertEquals("bank.example", claiming(outside).verifiedDomain("example.org"))
        // The sender signed in at their own server, which says nothing of the user's.
        assertFalse(submitted(outside, " from laptop by mail.shop.example with ESMTPSA id 2"))
        assertFalse(submitted(outside, " from localhost by localhost (Stalwart SMTP) with ESMTPSA id 3"))
        assertEquals("bank.example", claiming().verifiedDomain("example.org"))
    }

    @Test
    fun aDeliveryToTheMailboxIsNotASignIn() {
        assertFalse(submitted(" from mx.example.org by mail.example.org (Cyrus 3.8) with LMTPA; Sun, 27 Dec 2026"))
        assertFalse(submitted(" from mx.example.org by mail.example.org (Dovecot) with LMTP id a1", outside))
    }

    @Test
    fun aSignInShowsBeneathTheServersOwnDeliveryAndFilterSteps() {
        val delivery = " from mail.example.org by mail.example.org (Dovecot) with LMTP id a1"
        val postfix =
            " from laptop (unknown [10.0.0.2])\r\n\t(Authenticated sender: eve)\r\n\tby mail.example.org (Postfix) " +
                "with ESMTPSA id 4XyZ"
        val filtered = " from localhost by localhost (amavis) with ESMTP id b2"

        assertTrue(submitted(delivery, postfix))
        assertTrue(submitted(delivery, filtered, postfix))
        assertTrue(submitted(" from a by mail.example.org (Postfix) (Authenticated sender: eve)\r\n\twith ESMTP"))
    }
}
