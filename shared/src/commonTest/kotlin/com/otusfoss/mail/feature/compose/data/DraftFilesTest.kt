package com.otusfoss.mail.feature.compose.data

import com.otusfoss.mail.core.files.MAX_ATTACHMENT_BYTES
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendCancel
import com.otusfoss.mail.core.messages.domain.SendTime
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.BLOB_SESSION
import com.otusfoss.mail.testing.CopyNamingServer
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.composeMail
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Saving and sending a draft whose files the server names by the stored copy they are in. */
class DraftFilesTest {
    private val server = CopyNamingServer()
    private val bo = ADA_LOGIN.copy(id = "bo")
    private val mail =
        composeMail(adaConnections(BLOB_SESSION, adaLogins(bo), server.blobs, api = server::answer))
    private val opened =
        Draft(
            accountId = "ada",
            from = MailSender("Ada Lovelace", "ada@example.org"),
            to = listOf(MailSender("grace@example.org", "grace@example.org")),
            body = "See attached.",
            emailId = "opened",
            attachments =
                listOf("opened-0", "opened-1").map {
                    DraftAttachment(it, "$it.pdf", "application/pdf", 10, AttachmentBlob("ada", it))
                },
        )

    @Test
    fun aReopenedDraftSavesAgainAndAgainAndThenSends() =
        runTest {
            val first = mail.drafts.save(opened).getOrThrow()
            val second = mail.drafts.save(opened.copy(body = "Two", emailId = first)).getOrThrow()
            val third = mail.drafts.save(opened.copy(body = "Three", emailId = second)).getOrThrow()
            assertEquals(mapOf(third to listOf("$second-0", "$second-1")), server.copies)
            assertTrue(mail.sender.send(opened.copy(emailId = third), answered = null, SendTime.Now).isSuccess)
        }

    /** Undo waits for a held send to return, so the files are asked about once it is canceled. */
    @Test
    fun aHeldSendAsksNothingMoreAndItsCanceledCopySavesAgain() =
        runTest {
            val first = mail.drafts.save(opened).getOrThrow()
            val asked = server.fileReads
            val held = SendTime.Held(Instant.parse("2026-11-02T08:00:00Z"))
            val sent = mail.sender.send(opened.copy(emailId = first), answered = null, held).getOrThrow()
            assertEquals(asked, server.fileReads)

            server.copies -= first
            assertEquals(SendCancel.Stopped, mail.sender.cancel(sent))
            val again = mail.drafts.save(opened.copy(body = "Two", emailId = sent.emailId))
            assertEquals(listOf("${sent.emailId}-0", "${sent.emailId}-1"), server.copies[again.getOrThrow()])
        }

    @Test
    fun aCopyDeletedElsewhereDoesNotStopASaveOfAFileUploadedHere() =
        runTest {
            server.uploads += listOf("opened-0", "opened-1")
            val first = mail.drafts.save(opened.copy(emailId = null)).getOrThrow()
            server.copies -= first
            assertTrue(mail.drafts.save(opened.copy(body = "Two", emailId = first)).isSuccess)
        }

    @Test
    fun theOldCopyStaysWhileTheServerHasNotSaidWhereTheFilesAre() =
        runTest {
            server.refusesReads = true
            val first = mail.drafts.save(opened).getOrThrow()
            assertEquals(setOf("opened", first), server.copies.keys)
            server.refusesReads = false
            assertTrue(mail.drafts.save(opened.copy(body = "Two", emailId = first)).isSuccess)
        }

    @Test
    fun aLaterSaveTheServerDoesNotDescribeKeepsTheIdsThatWork() =
        runTest {
            val first = mail.drafts.save(opened).getOrThrow()
            server.refusesReads = true
            val second = mail.drafts.save(opened.copy(body = "Two", emailId = first)).getOrThrow()
            server.refusesReads = false
            val third = mail.drafts.save(opened.copy(body = "Three", emailId = second))
            assertEquals(listOf("$first-0", "$first-1"), server.copies[third.getOrThrow()])
        }

    @Test
    fun aCopyTheServerListsWithoutItsFilesKeepsTheOneBefore() =
        runTest {
            server.listsFiles = false
            val first = mail.drafts.save(opened).getOrThrow()
            assertEquals(setOf("opened", first), server.copies.keys)
            assertTrue(mail.drafts.save(opened.copy(body = "Two", emailId = first)).isSuccess)
        }

    @Test
    fun aFileDownloadsFromTheNewestCopyAfterASave() =
        runTest {
            val file = AttachmentBlob("ada", "opened-1")
            mail.drafts.save(opened).getOrThrow()
            assertContentEquals("u2".encodeToByteArray(), mail.uploads.download(file, "text/plain", 10).getOrThrow())
        }

    @Test
    fun anImageComesFromTheKeptPicturesAndAnyOtherFileFromTheServer() =
        runTest {
            val asked = mutableListOf<String>()
            val keeping =
                composeMail(
                    adaConnections(BLOB_SESSION, adaLogins(bo), server.blobs, api = server::answer),
                    keptPicture = { blob, _ -> Result.success(byteArrayOf(7)).also { asked += blob.blobId } },
                ).uploads
            val image = keeping.download(AttachmentBlob("ada", "opened-0"), "image/png", 10).getOrThrow()
            val text = keeping.download(AttachmentBlob("ada", "opened-1"), "text/plain", 10).getOrThrow()

            assertContentEquals(byteArrayOf(7), image)
            assertContentEquals("u2".encodeToByteArray(), text)
            assertEquals(listOf("opened-0"), asked)
        }

    @Test
    fun aDownloadIsBoundedByTheLimitOfAnAttachmentAlone() =
        runTest {
            val file = AttachmentBlob("ada", "opened-0")
            val bytes = mail.uploads.download(file, "text/plain", MAX_ATTACHMENT_BYTES).getOrThrow()
            assertContentEquals("u1".encodeToByteArray(), bytes)
            val failure = mail.uploads.download(file, "text/plain", maxBytes = 1).exceptionOrNull()
            assertEquals(UploadFailure.TooLarge, (failure as? UploadException)?.failure)
        }

    @Test
    fun aForwardedFileStillDownloadsOnceTheSavedCopyIsGone() =
        runTest {
            server.uploads += listOf("opened-0", "opened-1")
            val first = mail.drafts.save(opened.copy(emailId = null)).getOrThrow()
            server.copies -= first
            val file = AttachmentBlob("ada", "opened-0")
            assertContentEquals("u1".encodeToByteArray(), mail.uploads.download(file, "text/plain", 10).getOrThrow())
        }

    @Test
    fun anotherAccountsDraftAndFileWithTheSameIdsStayItsOwn() =
        runTest {
            val first = mail.drafts.save(opened).getOrThrow()
            val adas = server.copies.getValue(first)
            server.uploads += "opened-1"
            val inBo = opened.attachments.takeLast(1).map { it.copy(blob = AttachmentBlob("bo", it.id)) }
            mail.drafts.save(opened.copy(accountId = "bo", emailId = first, attachments = inBo)).getOrThrow()
            // Both accounts share this fake server, but Bo's save destroyed Bo's email of that id.
            server.copies[first] = adas

            val second = mail.drafts.save(opened.copy(body = "Two", emailId = first)).getOrThrow()
            assertEquals(listOf("$first-0", "$first-1"), server.copies[second])
        }
}
