package com.otusfoss.mail.feature.read.domain

import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ForwardTest {
    private val page =
        MailMessage(
            "a1/m1",
            MailSender("Grace Hopper", "grace@example.org"),
            "Plan",
            "Hi, the plan is",
            ReceivedAt("2026-10-12", "09:14"),
            MailLocation("Inbox", "Ada", "a1", "ada@example.org"),
            emailId = "m1",
        )
    private val pdf = MailAttachment("plan.pdf", "application/pdf", 3, "pdf")
    private val logo = MailAttachment("logo.png", "image/png", 3, "logo")

    @Test
    fun aForwardQuotesTheWholeBodyAndCarriesWhatTheBodySaysItShould() {
        val content =
            MessageContent(
                "Hi, the plan is attached.",
                truncated = false,
                html = null,
                attachments = listOf(pdf),
                forwardFiles = listOf(pdf, logo),
            )
        val forward = forwardOf(page, content)
        assertEquals("Hi, the plan is attached.", forward.original.body)
        assertEquals(false, forward.original.bodyTruncated)
        assertEquals(listOf(pdf, logo), forward.files)
    }

    @Test
    fun aBodyThatCannotLoadForwardsThePreviewAsCutShort() {
        val forward = forwardOf(page, null)
        assertEquals("Hi, the plan is", forward.original.body)
        assertTrue(forward.original.bodyTruncated)
        assertTrue(forward.files.isEmpty())
    }
}
