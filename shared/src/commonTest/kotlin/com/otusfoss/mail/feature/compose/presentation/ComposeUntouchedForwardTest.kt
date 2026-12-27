package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.mail.core.files.MAX_ATTACHMENT_BYTES
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalMessage
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.feature.compose.domain.AttachmentUploads
import com.otusfoss.mail.testing.FakeDrafts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A forward from Work, which has no address to send from, so Write picks one of Home. Until the user
 * picks an address or writes something, no mail of Work may reach Home's server.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ComposeUntouchedForwardTest {
    private val home = SendIdentity("1", MailSender("Home", "home@example.com", "home"))
    private val drafts = FakeDrafts(signed = listOf(home))
    private val uploads = mutableListOf<String>()
    private val server =
        object : AttachmentUploads {
            override suspend fun maxBytes(accountId: String) = MAX_ATTACHMENT_BYTES

            override suspend fun upload(
                accountId: String,
                bytes: ByteArray,
                type: String,
            ): Result<AttachmentBlob> {
                uploads += accountId
                return Result.success(AttachmentBlob(accountId, "copy"))
            }

            override suspend fun download(
                blob: AttachmentBlob,
                type: String,
                maxBytes: Int,
            ) = Result.success(byteArrayOf(1))
        }
    private val original =
        OriginalMessage(
            accountId = "work",
            emailId = "m1",
            subject = "Plan",
            from = MailSender("Grace", "grace@example.org"),
            to = listOf(MailSender("Work", "work@example.com")),
            cc = emptyList(),
            sentLabel = "2026-10-12 09:14",
            body = "See the file.",
        )

    private val forward =
        ComposeRequest.Forward(original, listOf(MailAttachment("plan.pdf", "application/pdf", 3, "pdf")))

    private fun TestScope.opened(request: ComposeRequest = forward): ComposeState {
        val state =
            ComposeState(
                ComposeServices(drafts, { _, _ -> emptyList() }, uploads = server),
                backgroundScope,
                request,
                ComposeOrigin(
                    "work",
                    listOf(ComposeAccount("work", "Work"), ComposeAccount("home", "Home")),
                    listOf("home@example.com"),
                ),
                saveDelayMillis = DELAY,
            )
        backgroundScope.launch { state.attachments.follow() }
        state.loadIdentities()
        settle()
        assertEquals(home.sender, state.draft.from)
        return state
    }

    private fun TestScope.settle() {
        Snapshot.sendApplyNotifications()
        runCurrent()
        advanceTimeBy(DELAY + 1)
    }

    @Test
    fun openingAndClosingItCopiesNothing() =
        runTest {
            val state = opened()
            state.close()
            settle()
            assertEquals(emptyList(), uploads)
            assertEquals(emptyList(), drafts.saved)
        }

    @Test
    fun undoOfDiscardCopiesNothingEither() =
        runTest {
            val first = opened()
            first.discard()
            opened(first.reopening())
            assertEquals(emptyList(), uploads)
        }

    @Test
    fun itsFilesMoveOnceTheUserWrites() =
        runTest {
            val state = opened()
            state.edit { it.copy(body = "Look at this") }
            settle()
            assertEquals(listOf("home"), uploads)
            assertEquals(listOf("home"), state.draft.attachments.map { it.blob?.accountId })
        }

    @Test
    fun itsFilesMoveOnceTheUserPicksTheAddress() =
        runTest {
            opened().chooseFrom(home)
            settle()
            assertEquals(listOf("home"), uploads)
        }

    private companion object {
        const val DELAY = 1_000L
    }
}
