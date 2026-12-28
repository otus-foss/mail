package com.otusfoss.mail.app

import com.otusfoss.mail.core.files.InMemoryDownloadFolder
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.feature.read.data.AttachmentCache
import com.otusfoss.mail.testing.mailMessage
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ForegroundAttachmentsTest {
    private val foreground = Foreground()
    private val running = mutableListOf<Int>()
    private val file = MailAttachment("photo.jpg", "image/jpeg", size = 1, blobId = "b1")

    @Test
    fun theUserWaitsForAFileToOpenAndNotForAThumbnail() =
        runTest {
            thumbnailAndOpen().forEach { it() }

            assertEquals(listOf(0, 1), running)
        }

    /** A thumbnail and an Open, each on an empty folder, so both download. */
    private fun thumbnailAndOpen(): List<suspend () -> Unit> =
        listOf(
            { attachments().fetchForThumbnail(mailMessage("m1"), file) },
            { attachments().fetch(mailMessage("m1"), file) },
        )

    private fun attachments() =
        AttachmentCache(
            { _, _, into ->
                running += foreground.activity.value.running
                into.append(byteArrayOf(1))
                true
            },
            InMemoryDownloadFolder(),
        ).watched(foreground)
}
