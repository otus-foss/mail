package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.MailAttachment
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
    fun frequencyCountsTheGapsOverTheWeeksSpanned() {
        val weekly = listOf("2026-10-15T08:00:00Z", "2026-10-08T08:00:00Z", "2026-10-01T08:00:00Z").map(Instant::parse)
        assertEquals(1.0, perWeek(weekly))
        assertNull(perWeek(weekly.take(2)), "Two mails are too few to tell")
    }
}
