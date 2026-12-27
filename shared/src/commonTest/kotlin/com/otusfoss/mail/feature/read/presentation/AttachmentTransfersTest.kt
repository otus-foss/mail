package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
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
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** A downloaded file opens only while the user still looks at the mail it came with. */
@OptIn(ExperimentalCoroutinesApi::class)
class AttachmentTransfersTest {
    private val file = MailAttachment("report.pdf", "application/pdf", size = 10, blobId = "b1")
    private val stored = StoredFile("/tmp/report.pdf", file.name, file.type, file.size, kept = false)
    private val downloaded = CompletableDeferred<StoredFile?>()
    private val opened = mutableListOf<StoredFile>()
    private val toasts = ToastState()

    private fun TestScope.transfers() = AttachmentTransfers(Downloads(), Files(), toasts) { launch { it() } }

    @Test
    fun aFileOpensOnceItIsThere() =
        runTest {
            transfers().open(mailMessage("m1"), file)
            downloaded.complete(stored)
            runCurrent()
            assertEquals(listOf(stored), opened)
        }

    @Test
    fun aFileThatArrivesAfterThePageClosedWaitsForATap() =
        runTest {
            val transfers = transfers()
            transfers.open(mailMessage("m1"), file)
            transfers.left = true
            downloaded.complete(stored)
            runCurrent()
            assertEquals(emptyList(), opened)
            val toast = toasts.messages.single()
            assertEquals("Downloaded report.pdf", toast.text)
            toast.action?.onClick?.invoke()
            runCurrent()
            assertEquals(listOf(stored), opened)
        }

    @Test
    fun withNowhereToPutAFileTheTapSaysSo() =
        runTest {
            val transfers = AttachmentTransfers(Downloads(), saved = null, toasts) { launch { it() } }

            transfers.open(mailMessage("m1"), file)
            transfers.save(mailMessage("m1"), listOf(file))

            assertEquals(
                listOf("Couldn't open report.pdf", "Couldn't save report.pdf"),
                toasts.messages.map { it.text },
            )
        }

    private inner class Downloads : OfflineAttachments {
        override suspend fun fetch(
            message: MailMessage,
            file: MailAttachment,
            progress: (Long) -> Unit,
        ) = downloaded.await()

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

    private inner class Files : SavedFiles {
        override suspend fun save(
            name: String,
            type: String,
            bytes: ByteArray,
        ) = false

        override suspend fun save(file: StoredFile) = false

        override suspend fun open(file: StoredFile): Boolean = opened.add(file)
    }
}
