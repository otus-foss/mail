package com.otusfoss.mail.live

import com.otusfoss.core.jmap.JmapException
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.feature.read.data.storedKey
import kotlinx.coroutines.flow.last
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveReadingTest {
    @Test
    fun loadsThePlainAndHtmlBodiesAndTheHeaders() =
        live { server ->
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            val body = "First line.\nZürich, 10 °C, and an emoji 🦉."
            val html = "<p>First line.<br><b>Zürich</b>, 10 °C, and an emoji 🦉.</p>"
            other.create(folder, SeedMail("Plain", body = body))
            other.create(folder, SeedMail("Weather", body = "Only in the plain part.", html = html))
            val mail = LiveMail.signedIn(server)
            val row = mail.row(folder, "Weather")

            suspend fun content(row: MailMessage): MessageContent =
                assertNotNull(
                    mail.services.bodies
                        .content(row)
                        .last(),
                )

            fun MessageContent.lines() = text.replace("\r\n", "\n").trimEnd()
            val plain = content(mail.row(folder, "Plain"))
            assertEquals(body, plain.lines())
            assertNull(plain.html)
            // The text of a mail with a page is what the page shows.
            val page = content(row)
            assertEquals(body, page.lines())
            assertTrue("<b>Zürich</b>" in assertNotNull(page.html).html)

            val headers = assertNotNull(mail.services.headers.headers(row))
            assertTrue(headers.any { it.name.equals("Subject", ignoreCase = true) })
        }

    @Test
    fun cutsAVeryLongBodyAndSaysSo() =
        live { server ->
            assumeFalse("The low upload limit refuses a mail this large", server.limits)
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            other.create(folder, SeedMail("Long", body = "All work and no play.\n".repeat(60_000)))
            val mail = LiveMail.signedIn(server)

            val content =
                assertNotNull(
                    mail.services.bodies
                        .content(mail.row(folder, "Long"))
                        .last(),
                )
            assertTrue(content.truncated, "A body over 1 MB must be marked as cut")
        }

    @Test
    fun uploadsAnAttachmentAndDownloadsItAgain() =
        live { server ->
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            val mail = LiveMail.signedIn(server)
            val bytes = ByteArray(40_000) { (it % 251).toByte() }
            val blob =
                mail.services.uploads
                    .upload(mail.loginId, bytes, "application/octet-stream")
                    .getOrThrow()
            val file = SeedFile(blob.blobId, "Données 2026.bin", "application/octet-stream")
            other.create(folder, SeedMail("A file", attachment = file))

            val row = mail.row(folder, "A file")
            val content =
                assertNotNull(
                    mail.services.bodies
                        .content(row)
                        .last(),
                )
            val attachment = content.attachments.single()
            assertEquals("Données 2026.bin", attachment.name)
            assertNotNull(mail.services.attachments.fetch(row, attachment))
            val stored = mail.services.stores.downloads
            assertContentEquals(bytes, stored.read(attachment.storedKey(mail.loginId)))
        }

    @Test
    fun refusesAnUploadOverTheServersLimitBeforeSendingIt() =
        live { server ->
            val mail = LiveMail.signedIn(server)
            val session = OtherClient(server, server.user).connection.session()
            val limit = assertNotNull(session.maxSizeUpload)
            assumeTrue("The limit is too large to fill in a test", limit < 64L * 1024 * 1024)
            val bytes = ByteArray(limit.toInt() + 1)

            val outcome = mail.services.uploads.upload(mail.loginId, bytes, "application/octet-stream")
            val failure = assertFailsWith<UploadException> { outcome.getOrThrow() }
            assertEquals(UploadFailure.TooLarge, failure.failure)
        }

    @Test
    fun aMissingBlobIsNamedAsMissing() =
        live { server ->
            val other = OtherClient(server, server.user)
            assertFailsWith<JmapException.BlobNotFound> {
                other.connection.download(other.account(), "Gnothing", "text/plain", maxBytes = 1_000)
            }
        }
}
