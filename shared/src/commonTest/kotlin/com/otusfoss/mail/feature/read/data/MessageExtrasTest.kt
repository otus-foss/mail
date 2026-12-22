package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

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
            listOf("report.pdf", "Attachment", "Attachment"),
            full.files("""<img src="cid:logo@x">""").map { it.name },
            "Read keeps naming them",
        )
    }

    @Test
    fun aPostHeaderMarksOnlyAPublicHttpsAddressAsOneClick() {
        val urls = listOf("<ignored>", "mailto:leave@lists.example.org?subject=bye", "https://lists.example.org/u/1")
        val plain = email.copy(listUnsubscribe = urls)
        assertEquals(
            Unsubscribe(web = "https://lists.example.org/u/1", mail = "mailto:leave@lists.example.org?subject=bye"),
            plain.unsubscribe(),
        )
        val oneClick = plain.copy(listUnsubscribePost = " List-Unsubscribe=One-Click ").unsubscribe()
        assertEquals(plain.unsubscribe()?.copy(oneClick = true), oneClick)
        val other = plain.copy(listUnsubscribePost = "List-Unsubscribe=Yes").unsubscribe()
        assertEquals(plain.unsubscribe(), other, "Only the pair of RFC 8058 is ever sent")
        val insecure =
            email
                .copy(
                    listUnsubscribe = listOf("http://lists.example.org/u/1"),
                    listUnsubscribePost = "List-Unsubscribe=One-Click",
                ).unsubscribe()
        assertEquals(Unsubscribe(web = "http://lists.example.org/u/1"), insecure, "Plain http is only opened")
        val local = "https://nas.lan:5001/u/1"
        val inside = email.copy(listUnsubscribe = listOf(local), listUnsubscribePost = "List-Unsubscribe=One-Click")
        assertEquals(Unsubscribe(web = local), inside.unsubscribe(), "A private address is only opened")
        assertNull(email.unsubscribe(), "Mail without the header cannot be left")
    }

    @Test
    fun theAddressesTheMailWasDeliveredToComeAlong() {
        val delivered =
            email.copy(
                listUnsubscribe = listOf("mailto:leave@lists.example.org"),
                deliveredTo = listOf(listOf(EmailAddress(email = "ada@alias.example.org")), null),
                originalTo = listOf(listOf(EmailAddress(email = "ada@alias.example.org"), EmailAddress(email = " "))),
            )
        assertEquals(listOf("ada@alias.example.org"), delivered.unsubscribe()?.deliveredTo)
        val listed = delivered.copy(listId = "\"Weekly\" <weekly.lists.example.org>")
        assertEquals("weekly.lists.example.org", listed.unsubscribe()?.listId)
    }

    @Test
    fun onlyTheTopmostDeliveryHeadersCount() {
        val probed =
            email.copy(
                listUnsubscribe = listOf("mailto:leave@lists.example.org"),
                deliveredTo =
                    listOf(
                        listOf(EmailAddress(email = "ada@alias.example.org")),
                        listOf(EmailAddress(email = "ada@other-alias.example.org")),
                    ),
                originalTo = listOf(null, listOf(EmailAddress(email = "ada@example.org"))),
            )
        assertEquals(listOf("ada@alias.example.org"), probed.unsubscribe()?.deliveredTo)
    }

    @Test
    fun theListIdNamesTheList() {
        assertEquals("Sentry weekly digest", listName("\"Sentry weekly digest\" <weekly.sentry.example>"))
        assertEquals("weekly.sentry.example", listIdentifier("\"Sentry weekly digest\" <weekly.sentry.example>"))
        assertNull(listName("<weekly.sentry.example>"))
        assertNull(listIdentifier("no brackets"))
    }

    @Test
    fun frequencyCountsTheGapsOverTheWeeksSpanned() {
        val weekly = listOf("2026-10-15T08:00:00Z", "2026-10-08T08:00:00Z", "2026-10-01T08:00:00Z").map(Instant::parse)
        assertEquals(1.0, perWeek(weekly))
        assertNull(perWeek(weekly.take(2)), "Two mails are too few to tell")
    }
}
