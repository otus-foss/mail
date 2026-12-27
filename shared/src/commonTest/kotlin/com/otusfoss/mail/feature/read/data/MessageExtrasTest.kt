package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.MailAttachment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MessageExtrasTest {
    private val logo = EmailBodyPart("2", "logo.png", "image/png", blobId = "b-logo", size = 900, cid = "Logo@x")
    private val report =
        EmailBodyPart(
            "3",
            "report.pdf",
            "application/pdf",
            blobId = "b-report",
            size = 240_000,
            disposition = "attachment",
        )
    private val email = EmailObject("e1", receivedAt = "2026-10-04T09:30:00Z", attachments = listOf(logo, report))

    @Test
    fun imagesTheHtmlShowsByCidAreNotListedAsFiles() {
        val files = email.files("""<p>Hi</p><img src="cid:logo@x">""")
        assertEquals(listOf(MailAttachment("report.pdf", "application/pdf", 240_000, "b-report")), files)
        assertEquals(listOf(logo), email.inlineParts("""<img src="CID:logo@x">"""), "Content-Ids match in any case")
    }

    @Test
    fun anImageTheHtmlDoesNotShowStaysAFile() {
        assertEquals(listOf("logo.png", "report.pdf"), email.files("<p>No images</p>").map { it.name })
        assertEquals(emptyList(), email.inlineParts(null))
    }

    @Test
    fun aForwardAttachesEveryFileThenTheImagesTheBodyShows() {
        val invite = EmailBodyPart("4", type = "text/calendar", blobId = "b-invite", size = 700)
        val mail = EmailBodyPart("5", type = "message/rfc822", blobId = "b-mail", size = 1_200)
        // Sent in a multipart/mixed body: in both text and HTML bodies, so not among the attachments.
        val photo = EmailBodyPart("6", "beach.jpg", "image/jpeg", blobId = "b-photo", size = 5_000)
        val words = EmailBodyPart("7", type = "text/plain", blobId = "b-words", size = 20)
        val full =
            email.copy(
                attachments = listOf(logo, report, invite, mail),
                textBody = listOf(words, photo),
                htmlBody = listOf(words, photo),
            )
        val carried = full.forwardFiles("""<img src="cid:logo@x">""")
        assertEquals(listOf("b-report", "b-invite", "b-mail", "b-photo", "b-logo"), carried.map { it.blobId })
        assertEquals(listOf("report.pdf", "", "", "beach.jpg", "logo.png"), carried.map { it.name })
        assertEquals(
            listOf("report.pdf", "Attachment", "Attachment", "beach.jpg"),
            full.files("""<img src="cid:logo@x">""").map { it.name },
            "Read keeps naming them, and lists the photo it does not draw",
        )
    }

    @Test
    fun aFileTheHtmlLinksToByCidStaysAFile() {
        val ticket = report.copy(cid = "ticket")
        val linked = email.copy(attachments = listOf(ticket))

        assertEquals(listOf("report.pdf"), linked.files("""<a href="cid:ticket">Ticket</a>""").map { it.name })
    }
}
