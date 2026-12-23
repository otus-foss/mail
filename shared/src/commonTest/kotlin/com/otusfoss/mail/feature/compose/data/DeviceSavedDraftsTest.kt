package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.data.DeviceDrafts
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.DraftFailure
import com.otusfoss.mail.core.messages.domain.Signature
import com.otusfoss.mail.core.messages.domain.WaitingDraftStore
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.FakeDrafts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** A draft that waits on the device keeps the images its saved signature shows. */
class DeviceSavedDraftsTest {
    private val map = InMemoryStringMapStore()
    private val server = FakeDrafts().apply { failure = DraftFailure.Mail(MailFailure.Unreachable) }
    private val logo =
        DraftAttachment("image0", "", "image/png", 3, AttachmentBlob("ada", "b-logo"), inline = true)
    private val signature = Signature("<img src=\"cid:image0@otus.mail\">", "Ada", listOf(logo))

    private fun device() = DeviceDrafts(server, DeviceStore(map, WaitingDraftStore), io = Dispatchers.Unconfined)

    private suspend fun load(whole: Boolean): Draft {
        val id = device().save(Draft("ada", body = "Hi", signature = signature)).getOrThrow()
        // Another instance, as after a restart.
        return assertNotNull(DeviceSavedDrafts(device()) { _, _, _ -> null }.load("ada", id, whole))
    }

    @Test
    fun aWaitingDraftOpensWithItsSignatureImages() =
        runTest {
            val draft = load(whole = false)
            assertEquals(signature, draft.signature)
            assertEquals(emptyList(), draft.attachments)
        }

    @Test
    fun aWholeWaitingDraftShowsTheSignatureImagesInItsBody() =
        runTest {
            val draft = load(whole = true)
            assertEquals(listOf(logo), draft.attachments)
            assertEquals(Signature(), draft.signature)
        }
}
