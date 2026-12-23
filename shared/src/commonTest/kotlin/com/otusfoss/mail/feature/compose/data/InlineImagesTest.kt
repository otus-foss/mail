package com.otusfoss.mail.feature.compose.data

import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.Signature
import com.otusfoss.mail.testing.DraftServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Signature and body images in a saved draft: only `<img>` sources become parts of the message. */
class InlineImagesTest {
    private val server = DraftServer()
    private val uploads get() = server.uploads
    private val created get() = server.created

    @Test
    fun textThatLooksLikeADataUriIsSavedAsWritten() =
        runTest {
            val text = "<p>data:image/png;base64,iVBOR and data:x;base64,abc</p>"
            val saved = server.drafts.save(Draft("ada", body = "text", html = text))
            assertEquals("e9", saved.getOrThrow())
            assertTrue(uploads.isEmpty(), "Nothing in the text is uploaded")
            assertTrue(text in server.html, server.html)
        }

    @Test
    fun anImageWhoseDataDoesNotDecodeIsLeftAsItIs() =
        runTest {
            val broken = """<img src="data:image/png;base64,AA==AA" alt="">"""
            val saved = server.drafts.save(Draft("ada", body = "Hi", signature = Signature(html = broken)))
            assertEquals("e9", saved.getOrThrow())
            assertTrue(uploads.isEmpty())
            assertTrue(broken in server.html, server.html)
        }

    @Test
    fun onlyTheImageSourceBecomesAPartAndTheSameTextElsewhereStays() =
        runTest {
            val uri = "data:image/png;base64,iVBORw0K\n Ggo="
            val signature = """<div><img width="96" src="$uri"></div>"""
            val draft = Draft("ada", body = "See $uri", signature = Signature(html = signature))
            server.drafts.save(draft).getOrThrow()
            assertEquals(listOf("image/png"), uploads)
            val html = server.html
            assertTrue("""<img width="96" src="cid:image0@otus.mail">""" in html, html)
            assertTrue("See data:image/png;base64,iVBORw0K" in html, "The body's text is not an image")
        }

    @Test
    fun aSignatureImageUploadsOnceForEverySaveThatShowsIt() =
        runTest {
            val signature = Signature(html = """<img src="data:image/png;base64,iVBORw0KGgo=" width="96">""")
            val drafts = server.drafts
            drafts.save(Draft("ada", body = "Hi", signature = signature)).getOrThrow()
            drafts.save(Draft("ada", body = "Hi there", signature = signature)).getOrThrow()
            assertEquals(1, uploads.size, "The second save reuses the upload")
            assertTrue("cid:image0@otus.mail" in server.html)
            val parts = created.last().substringAfter("\"multipart/related\"")
            assertTrue("\"blobId\":\"B1\"" in parts, parts)
        }

    @Test
    fun aNewImageLeavesTheNamesOfThePartsAlreadyShown() =
        runTest {
            val photo =
                DraftAttachment("image0", "", "image/jpeg", 3, AttachmentBlob("ada", "photo"), inline = true)
            val body = """<p>Hi</p><img src="cid:image0@otus.mail">"""
            val signature = Signature(html = """<img src="data:image/png;base64,iVBORw0KGgo=" width="96">""")
            server.drafts
                .save(Draft("ada", body = "Hi", html = body, signature = signature, attachments = listOf(photo)))
                .getOrThrow()
            assertEquals(
                mapOf<String?, String?>("image0@otus.mail" to "photo", "image1@otus.mail" to "B1"),
                server.parts.associate { it.cid to it.blobId },
            )
            assertTrue("""<img src="cid:image1@otus.mail" width="96">""" in server.html, server.html)
        }
}
