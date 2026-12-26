package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.BLOB_SESSION
import com.otusfoss.mail.testing.CopyNamingServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.composeMail
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * A reopened draft whose files only the server holds, moved between accounts of servers that name a
 * file by the stored copy it is in. Both accounts share one fake server.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ComposeMovedFilesTest {
    private val server = CopyNamingServer()
    private val ada = SendIdentity("ada", MailSender("Ada", "ada@example.org", "ada"))
    private val bo = SendIdentity("bo", MailSender("Bo", "bo@example.org", "bo"))

    @Test
    fun aDraftMovedAwaySavedAndMovedBackSavesWithItsFiles() =
        runTest {
            val state = opened()
            moveTo(state, bo)
            state.withSaved()
            assertEquals(setOf("copy1"), server.copies.keys)
            moveTo(state, ada)
            state.withSaved()
            assertNull(state.notice)
            assertEquals("ada", state.stored?.accountId)
            assertEquals(mapOf("copy2" to listOf("u1", "u2")), server.contentsOfCopies())
        }

    @Test
    fun theCopyWithTheFilesStaysWhileTheOtherAccountLacksThem() =
        runTest {
            val state = opened()
            server.refusesUploads = true
            moveTo(state, bo)
            state.withSaved()
            assertEquals(mapOf("opened" to listOf("u1", "u2"), "copy1" to emptyList()), server.contentsOfCopies())

            server.refusesUploads = false
            state.draft.attachments.forEach { state.attachments.retry(it.id) }
            runCurrent()
            assertEquals(emptyMap(), state.attachments.failures)
            assertEquals(listOf("bo", "bo"), state.draft.attachments.map { it.blob?.accountId })
            state.withSaved()
            assertEquals(mapOf("copy2" to listOf("u1", "u2")), server.contentsOfCopies())
        }

    @Test
    fun aDraftMovedBackDuringTheSaveKeepsItsFilesAndReplacesItsFirstCopy() =
        runTest {
            val state = opened()
            moveTo(state, bo)
            val answer = CompletableDeferred<Unit>()
            waitFor = answer
            val saving = launch { state.withSaved() }
            runCurrent()
            moveTo(state, ada)
            waitFor = null
            answer.complete(Unit)
            saving.join()
            assertEquals(setOf("opened", "copy1"), server.copies.keys)
            state.withSaved()
            assertNull(state.notice)
            assertEquals(mapOf("copy2" to listOf("u1", "u2")), server.contentsOfCopies())
        }

    @Test
    fun discardingADraftWhoseFilesNeverArrivedDeletesBothCopies() =
        runTest {
            val state = opened()
            server.refusesUploads = true
            moveTo(state, bo)
            state.withSaved()
            state.discard()()
            runCurrent()
            assertEquals(emptySet(), server.copies.keys)
        }

    @Test
    fun aCopyAnotherClientSentWhileItsFilesMovedIsKept() =
        runTest {
            val state = openedAndMovedWithoutItsFiles()
            server.sent += "opened"

            server.refusesUploads = false
            state.draft.attachments.forEach { state.attachments.retry(it.id) }
            runCurrent()
            state.withSaved()

            assertEquals(setOf("opened", "copy2"), server.copies.keys)
        }

    @Test
    fun discardingADraftKeepsTheCopyAnotherClientSent() =
        runTest {
            val state = openedAndMovedWithoutItsFiles()
            server.sent += "opened"

            state.discard()()
            runCurrent()

            assertEquals(setOf("opened"), server.copies.keys)
        }

    @Test
    fun aDraftMovedBackDoesNotReplaceTheCopyAnotherClientSent() =
        runTest {
            val state = openedAndMovedWithoutItsFiles()
            server.sent += "opened"

            moveTo(state, ada)
            state.withSaved()

            assertEquals(setOf("opened", "copy2"), server.copies.keys)
        }

    private suspend fun TestScope.openedAndMovedWithoutItsFiles(): ComposeState {
        val state = opened()
        server.refusesUploads = true
        moveTo(state, bo)
        state.withSaved()
        return state
    }

    private var waitFor: CompletableDeferred<Unit>? = null

    private suspend fun answer(body: String): String {
        waitFor?.await()
        return server.answer(body)
    }

    private fun TestScope.opened(): ComposeState {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val engine = stalwartLike(BLOB_SESSION, server.blobs, ::answer, dispatcher, server::upload)
        val mail = composeMail(JmapConnections(JmapClient(engine), adaLogins(ADA_LOGIN.copy(id = "bo")), dispatcher))
        val draft =
            Draft(
                accountId = "ada",
                from = ada.sender,
                body = "See attached.",
                emailId = "opened",
                attachments =
                    listOf("opened-0", "opened-1").map {
                        DraftAttachment(it, "$it.pdf", "application/pdf", 2, AttachmentBlob("ada", it))
                    },
            )
        val state =
            ComposeState(
                ComposeServices(mail.drafts, { _, _ -> emptyList() }, uploads = mail.uploads),
                backgroundScope,
                ComposeRequest.Resume(draft, ComposeRequest.New(), asSaved = true),
                ComposeOrigin("ada", listOf(ComposeAccount("ada", "Ada"), ComposeAccount("bo", "Bo")), emptyList()),
            )
        backgroundScope.launch { state.attachments.follow() }
        runCurrent()
        return state
    }

    private fun TestScope.moveTo(
        state: ComposeState,
        identity: SendIdentity,
    ) {
        state.chooseFrom(identity)
        Snapshot.sendApplyNotifications()
        runCurrent()
    }
}
