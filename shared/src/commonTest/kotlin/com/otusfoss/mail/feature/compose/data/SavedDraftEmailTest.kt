package com.otusfoss.mail.feature.compose.data

import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject
import kotlin.test.Test
import kotlin.test.assertEquals

class SavedDraftEmailTest {
    private val text = EmailBodyPart(partId = "t", type = "text/plain")
    private val html = EmailBodyPart(partId = "h", type = "text/html")
    private val logo = EmailBodyPart(blobId = "b-logo", type = "image/png", name = "logo.png", cid = "logo@otus.mail")
    private val file = EmailBodyPart(blobId = "b-file", type = "application/pdf", name = "plan.pdf")

    private fun email(
        plain: String?,
        formatted: String,
    ) = EmailObject(
        id = "e1",
        receivedAt = "2026-11-09T10:00:00Z",
        textBody = listOfNotNull(text.takeIf { plain != null }) + listOfNotNull(html.takeIf { plain == null }),
        htmlBody = listOf(html, logo),
        attachments = listOf(logo, file),
        bodyValues = listOfNotNull(plain?.let { "t" to EmailBodyValue(it) }, "h" to EmailBodyValue(formatted)).toMap(),
    )

    @Test
    fun aLineStartingWithOnKeepsTheWholeBody() {
        val saved =
            email(
                "Thanks\nOn Monday we meet\n\n-- \nAda",
                "Thanks<br>On Monday we meet<br><div class=\"otus-signature\">Ada <img src=\"cid:logo@otus.mail\"></div>",
            ).toDraft("ada", whole = false)
        assertEquals("Thanks\nOn Monday we meet", saved.body)
        assertEquals("Thanks<br>On Monday we meet", saved.html)
    }

    @Test
    fun theSignaturesImageGoesWithItAndOtherFilesStay() {
        val formatted = "Hi<br><div class=\"otus-signature\"><img src=\"cid:logo@otus.mail\"></div>"
        val saved = email("Hi\n\n-- \nAda", formatted).toDraft("ada", whole = false)
        assertEquals(listOf("plan.pdf"), saved.attachments.map { it.name })
        assertEquals(listOf("logo@otus.mail" to "b-logo"), saved.signature.images.map { it.cid to it.blob?.blobId })
        val whole = email("Hi\n\n-- \nAda", formatted).toDraft("ada", whole = true)
        assertEquals(listOf("logo.png" to true, "plan.pdf" to false), whole.attachments.map { it.name to it.inline })
    }

    @Test
    fun attachedTextAndHtmlFilesStayBesideTheBody() {
        val notes = EmailBodyPart("n", "server.log", "text/plain", blobId = "b-log", size = 9)
        val page = EmailBodyPart("w", "report.html", "text/html", blobId = "b-page", size = 9)
        val unnamed = EmailBodyPart("u", type = "text/plain", blobId = "b-note", disposition = "attachment")
        val saved = email("See attached.", "See attached.").copy(attachments = listOf(notes, page, unnamed))
        val files = saved.toDraft("ada", whole = false).attachments
        assertEquals(listOf("b-logo", "b-log", "b-page", "b-note"), files.map { it.blob?.blobId })
    }

    @Test
    fun aSignatureImageAnotherAppNamedGetsTheNameOfItsPart() {
        val renamed = logo.copy(cid = "part1@example.org")
        val formatted = "Hi<br><div class=\"otus-signature\"><img src=\"cid:part1@example.org\"></div>"
        val saved = email("Hi", formatted).copy(attachments = listOf(renamed)).toDraft("ada", whole = false)
        assertEquals("<img src=\"cid:b-logo@otus.mail\">", saved.signature.html)
        assertEquals(listOf("b-logo@otus.mail"), saved.signature.images.map { it.cid })
    }

    @Test
    fun oneImageUnderTwoNamesInTheTextAndTheSignatureIsOnePart() {
        val photo = logo.copy(cid = "photo@otus.mail")
        val formatted =
            "<img src=\"cid:photo@otus.mail\"><br><div class=\"otus-signature\"><img src=\"cid:logo@otus.mail\"></div>"
        val saved = email("Hi", formatted).copy(attachments = listOf(photo, logo)).toDraft("ada", whole = false)
        assertEquals(listOf("photo@otus.mail"), saved.attachments.map { it.cid })
        assertEquals("<img src=\"cid:photo@otus.mail\">", saved.signature.html)
        assertEquals(listOf("photo@otus.mail"), saved.signature.images.map { it.cid })
    }

    @Test
    fun aBodySplitAroundAFileKeepsBothParts() {
        val second = EmailBodyPart(partId = "h2", type = "text/html")
        val split = email("Dear Ruby\nPrices exclude VAT", "<p>Dear Ruby</p>")
        val saved =
            split
                .copy(
                    htmlBody = listOf(html, second),
                    bodyValues = split.bodyValues + ("h2" to EmailBodyValue("<p>Prices exclude VAT</p>")),
                ).toDraft("ada", whole = false)
        assertEquals("<p>Dear Ruby</p>\n<p>Prices exclude VAT</p>", saved.html)
    }

    @Test
    fun twoFilesWithTheSameBytesStayTwo() {
        val twice = listOf(file.copy(name = "english.pdf"), file.copy(name = "french.pdf"))
        val files = email("Hi", "Hi").copy(htmlBody = listOf(html), attachments = twice).toDraft("ada", false)
        assertEquals(listOf("english.pdf", "french.pdf"), files.attachments.map { it.name })
        assertEquals(
            2,
            files.attachments
                .map { it.id }
                .distinct()
                .size,
        )
    }

    @Test
    fun anotherAppsHtmlOnlyDraftKeepsItsHtmlAndReadsItAsText() {
        val saved = email(null, "<p>Hello <b>Ada</b></p><br><div>Grace</div>").toDraft("ada", whole = false)
        assertEquals("Hello Ada\n\nGrace", saved.body)
        assertEquals("<p>Hello <b>Ada</b></p><br><div>Grace</div>", saved.html)
    }
}
