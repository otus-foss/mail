package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.core.designsystem.mail.compose.elements.RichText
import com.otusfoss.mail.core.files.MAX_ATTACHMENT_BYTES
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalMessage
import com.otusfoss.mail.feature.compose.domain.AttachmentUploads
import com.otusfoss.mail.feature.compose.domain.startDraft
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The files a forward starts with, which only the server holds, as the draft moves between accounts. */
@OptIn(ExperimentalCoroutinesApi::class)
class ComposeForwardedFilesTest {
    private val original =
        OriginalMessage(
            accountId = "a1",
            emailId = "m1",
            subject = "Plan",
            from = MailSender("Grace Hopper", "grace@example.org"),
            to = listOf(MailSender("Ada Lovelace", "ada@example.org")),
            cc = emptyList(),
            sentLabel = "2026-10-12 09:14",
            body = "See the files.",
        )
    private val files =
        listOf(
            MailAttachment("plan.pdf", "application/pdf", 3, "pdf"),
            MailAttachment("board.png", "image/png", 3, "png"),
        )

    /** A server that keeps what it was asked for; [offline] and [limit] make it refuse. */
    private class Server : AttachmentUploads {
        val downloads = mutableListOf<AttachmentBlob>()
        val uploads = mutableListOf<Pair<String, String>>()
        var offline = false
        var limit = MAX_ATTACHMENT_BYTES

        override suspend fun maxBytes(accountId: String) = limit

        override suspend fun upload(
            accountId: String,
            bytes: ByteArray,
            type: String,
        ): Result<AttachmentBlob> {
            uploads += accountId to bytes.decodeToString()
            return Result.success(AttachmentBlob(accountId, "new-${uploads.size}"))
        }

        override suspend fun download(
            blob: AttachmentBlob,
            type: String,
            maxBytes: Int,
        ): Result<ByteArray> {
            downloads += blob
            return if (offline) {
                Result.failure(UploadException(UploadFailure.Failed))
            } else {
                Result.success(blob.blobId.encodeToByteArray())
            }
        }
    }

    private inner class Forward(
        val server: Server = Server(),
    ) {
        var accountId by mutableStateOf("a1")
        var draft by mutableStateOf(
            ComposeRequest.Forward(original, files).startDraft("a1", emptyList()).attachments,
        )
        val body = RichText()

        fun attachments(scope: TestScope): ComposeAttachments {
            val attachments =
                ComposeAttachments(
                    services = ComposeAttachmentServices(files = null, uploads = server),
                    scope = scope.backgroundScope,
                    body = body,
                    accountId = { accountId },
                    attachments = { draft },
                    change = { draft = it(draft) },
                )
            scope.backgroundScope.launch { attachments.follow() }
            return attachments
        }

        fun moveTo(
            account: String,
            scope: TestScope,
        ) {
            accountId = account
            Snapshot.sendApplyNotifications()
            scope.runCurrent()
        }
    }

    @Test
    fun inItsOwnAccountNothingDownloadsOrUploads() =
        runTest {
            val forward = Forward()
            val attachments = forward.attachments(this)
            runCurrent()
            assertTrue(forward.server.downloads.isEmpty() && forward.server.uploads.isEmpty())
            assertTrue(forward.draft.none { attachments.uploading(it) })
            assertEquals(listOf("pdf", "png"), forward.draft.map { it.blob?.blobId })
        }

    @Test
    fun aMoveToAnotherAccountUploadsEachFileThere() =
        runTest {
            val forward = Forward()
            forward.attachments(this)
            runCurrent()
            forward.moveTo("a2", this)
            assertEquals(listOf("pdf", "png"), forward.server.downloads.map { it.blobId })
            assertEquals(listOf("a2" to "pdf", "a2" to "png"), forward.server.uploads)
            assertTrue(forward.draft.all { it.uploadedTo("a2") })
        }

    @Test
    fun movingBackUsesTheOriginalBlobsAgain() =
        runTest {
            val forward = Forward()
            forward.attachments(this)
            runCurrent()
            forward.moveTo("a2", this)
            forward.moveTo("a1", this)
            assertEquals(listOf("a2", "a2"), forward.server.uploads.map { it.first })
            assertEquals(listOf("pdf", "png"), forward.draft.map { it.blob?.blobId })
        }

    @Test
    fun aFileOverTheNewAccountsLimitSaysSoWithoutDownloading() =
        runTest {
            val forward = Forward(Server().apply { limit = 2 })
            val attachments = forward.attachments(this)
            runCurrent()
            forward.moveTo("a2", this)
            assertEquals(
                listOf(UploadFailure.TooLarge, UploadFailure.TooLarge),
                forward.draft.map { attachments.failures[it.id] },
            )
            assertTrue(forward.server.downloads.isEmpty())
        }

    @Test
    fun aMoveMadeOfflineOffersRetry() =
        runTest {
            val forward = Forward(Server().apply { offline = true })
            val attachments = forward.attachments(this)
            runCurrent()
            forward.moveTo("a2", this)
            val pdf = forward.draft.first()
            assertEquals(UploadFailure.Failed, attachments.failures[pdf.id])

            forward.server.offline = false
            attachments.retry(pdf.id)
            runCurrent()
            assertTrue(forward.draft.first().uploadedTo("a2"))
        }

    @Test
    fun aFailureIsForgottenOnceTheDraftIsBackWhereTheFileIs() =
        runTest {
            val forward = Forward(Server().apply { offline = true })
            val attachments = forward.attachments(this)
            runCurrent()
            forward.moveTo("a2", this)
            forward.moveTo("a1", this)
            assertTrue(attachments.failures.isEmpty())
        }

    @Test
    fun aForwardedImageShownInTheMessageDrawsFromTheServer() =
        runTest {
            val forward = Forward()
            val attachments = forward.attachments(this)
            val image = forward.draft.last()
            attachments.showInline(image.id, inline = true)
            assertContentEquals("png".encodeToByteArray(), attachments.bytes(image.source))
        }
}
