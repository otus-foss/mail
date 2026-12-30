package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.files.SaveOutcome
import com.otusfoss.mail.core.files.SavedFiles
import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.domain.OfflineAttachments
import com.otusfoss.mail.testing.mailMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A downloaded file opens only while the user still looks at the mail it came with: a PDF or image
 * in the app's viewer, the rest in another app.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AttachmentTransfersTest {
    private val pdf = attachment("report.pdf", "application/pdf")
    private val photo = attachment("seats.png", "image/png")
    private val archive = attachment("photos.zip", "application/zip")
    private val message = mailMessage("m1")
    private val downloads = Downloads()
    private val files = Files()
    private val viewed = mutableListOf<ViewedFile>()
    private val toasts = ToastState()

    private fun TestScope.transfers(viewer: Boolean = true): AttachmentTransfers {
        val view: (ViewedFile) -> Unit = { viewed += it }
        return AttachmentTransfers(downloads, files, toasts, { launch { it() } }, view.takeIf { viewer })
    }

    @Test
    fun aPdfAndAnImageOpenInTheViewerOnceTheyAreThere() =
        runTest {
            val transfers = transfers()
            for (file in listOf(pdf, photo)) {
                transfers.open(message, file)
                downloads.arrive(file)
                runCurrent()
            }
            assertEquals(listOf(pdf, photo).map { ViewedFile(message.id, it, stored(it)) }, viewed)
            assertEquals(emptyList(), files.opened)
            assertEquals("Opened seats.png", toasts.messages.last().text)
        }

    @Test
    fun otherKindsOpenInAnotherApp() =
        runTest {
            transfers().open(message, archive)
            downloads.arrive(archive)
            runCurrent()
            assertEquals(listOf(stored(archive)), files.opened)
            assertEquals(emptyList(), viewed)
        }

    @Test
    fun withoutAViewerAPdfOpensInAnotherApp() =
        runTest {
            transfers(viewer = false).open(message, pdf)
            downloads.arrive(pdf)
            runCurrent()
            assertEquals(listOf(stored(pdf)), files.opened)
        }

    @Test
    fun aFileThatArrivesAfterThePageClosedOpensInAnotherAppOnATap() =
        runTest {
            val transfers = transfers()
            transfers.open(message, pdf)
            transfers.left = true
            downloads.arrive(pdf)
            runCurrent()
            assertEquals(emptyList(), files.opened)
            val toast = toasts.messages.single()
            assertEquals("Downloaded report.pdf", toast.text)
            toast.action?.onClick?.invoke()
            runCurrent()
            assertEquals(listOf(stored(pdf)), files.opened)
            assertEquals(emptyList(), viewed)
        }

    @Test
    fun aSlowDownloadDoesNotOpenOverAFileOpenedLater() =
        runTest {
            val transfers = transfers()
            transfers.open(message, pdf)
            transfers.open(message, photo)
            downloads.arrive(photo)
            runCurrent()
            downloads.arrive(pdf)
            runCurrent()
            assertEquals(listOf(photo), viewed.map { it.file })
            val toast = toasts.messages.single { it.text == "Downloaded report.pdf" }
            toast.action?.onClick?.invoke()
            runCurrent()
            assertEquals(listOf(photo, pdf), viewed.map { it.file })
        }

    @Test
    fun tappingAWaitingFileAgainMakesItTheOneThatOpens() =
        runTest {
            val transfers = transfers()
            transfers.open(message, pdf)
            transfers.open(message, photo)
            transfers.open(message, pdf)
            downloads.arrive(photo)
            downloads.arrive(pdf)
            runCurrent()
            assertEquals(listOf(pdf), viewed.map { it.file })
            assertEquals(2, downloads.fetches)
        }

    @Test
    fun aDoubleTapOpensAFileOnce() =
        runTest {
            val transfers = transfers()
            transfers.open(message, archive)
            transfers.open(message, archive)
            downloads.arrive(archive)
            runCurrent()
            transfers.open(message, archive)
            runCurrent()
            assertEquals(listOf(stored(archive)), files.opened)

            advanceUntilIdle()
            transfers.open(message, archive)
            runCurrent()
            assertEquals(2, files.opened.size)
        }

    @Test
    fun aDoubleTapOnOpenInAppOpensOnce() =
        runTest {
            val transfers = transfers()
            transfers.openInApp(pdf, stored(pdf))
            transfers.openInApp(pdf, stored(pdf))
            runCurrent()
            assertEquals(listOf(stored(pdf)), files.opened)
        }

    @Test
    fun aFileNoAppOpensSaysSo() =
        runTest {
            files.opens = false
            transfers().openInApp(pdf, stored(pdf))
            runCurrent()
            assertEquals("Couldn't open report.pdf", toasts.messages.single().text)
        }

    @Test
    fun aSaveSaysWhereTheFileWent() =
        runTest {
            val said =
                listOf(SaveOutcome.Downloads, SaveOutcome.ChosenPlace, SaveOutcome.Failed, SaveOutcome.Canceled).map {
                    files.outcome = it
                    transfers().save(message, listOf(pdf))
                    downloads.arrive(pdf)
                    runCurrent()
                    val last = toasts.messages.lastOrNull()
                    last?.group?.let(toasts::dismiss)
                    last?.text
                }
            // A canceled save takes its sticky "Saving…" toast with it.
            assertEquals(listOf("Saved to Downloads", "Saved", "Couldn't save report.pdf", null), said)
        }

    @Test
    fun aSaveOfSeveralFilesCountsThoseThatFailed() =
        runTest {
            files.outcome = SaveOutcome.Failed
            transfers().save(message, listOf(pdf, photo))
            downloads.arrive(pdf)
            downloads.arrive(photo)
            runCurrent()
            assertEquals("Couldn't save 2 files", toasts.messages.single().text)
        }

    @Test
    fun aDoubleTapSavesOnce() =
        runTest {
            val transfers = transfers()
            transfers.save(message, listOf(pdf))
            transfers.save(message, listOf(pdf))
            downloads.arrive(pdf)
            runCurrent()
            assertEquals(listOf(stored(pdf)), files.saved)
        }

    private fun attachment(
        name: String,
        type: String,
    ) = MailAttachment(name, type, size = 10, blobId = name)

    private fun stored(file: MailAttachment) =
        StoredFile("/tmp/${file.name}", file.name, file.type, file.size, kept = false)

    /** Files that download once [arrive] says so. */
    private inner class Downloads : OfflineAttachments {
        private val waiting = mutableMapOf<String, CompletableDeferred<StoredFile?>>()
        var fetches = 0

        private fun of(file: MailAttachment) = waiting.getOrPut(file.name) { CompletableDeferred() }

        fun arrive(file: MailAttachment) {
            of(file).complete(stored(file))
        }

        override suspend fun fetch(
            message: MailMessage,
            file: MailAttachment,
            progress: (Long) -> Unit,
        ): StoredFile? {
            fetches++
            return of(file).await()
        }

        override suspend fun bytes(
            message: MailMessage,
            file: MailAttachment,
        ): ByteArray? = null

        override suspend fun isKept(
            message: MailMessage,
            file: MailAttachment,
        ) = false

        override suspend fun keep(
            message: MailMessage,
            file: MailAttachment,
            progress: (Long) -> Unit,
        ): StoredFile? = null

        override suspend fun remove(
            message: MailMessage,
            file: MailAttachment,
        ) = false
    }

    private class Files : SavedFiles {
        val opened = mutableListOf<StoredFile>()
        val saved = mutableListOf<StoredFile>()
        var opens = true
        var outcome = SaveOutcome.Downloads

        override suspend fun save(
            name: String,
            type: String,
            bytes: ByteArray,
        ) = false

        override suspend fun save(file: StoredFile): SaveOutcome {
            saved += file
            return outcome
        }

        override suspend fun open(file: StoredFile): Boolean {
            if (opens) opened += file
            return opens
        }
    }
}
