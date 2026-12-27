package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.DraftException
import com.otusfoss.mail.core.messages.domain.DraftFailure
import com.otusfoss.mail.core.messages.domain.DraftFollower
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.presentation.delete
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ComposeMigrationTest {
    private val work = SendIdentity("work", MailSender("Me", "work@example.org", "a"))
    private val home = SendIdentity("home", MailSender("Me", "home@example.org", "b"))

    @Test
    fun aFailedDestinationSaveKeepsTheSourceUntilRetrySucceeds() =
        runTest {
            val drafts = Copies()
            val state = state(drafts)
            advanceTimeBy(DELAY + 1)
            drafts.fail = "b"
            state.chooseFrom(home)
            advanceTimeBy(DELAY + 1)
            assertEquals(
                setOf("a"),
                drafts.copies.values
                    .map { it.accountId }
                    .toSet(),
            )
            assertTrue(drafts.removed.isEmpty())
            assertNotNull(state.notice)

            drafts.fail = null
            state.close()
            runCurrent()
            assertEquals(
                setOf("b"),
                drafts.copies.values
                    .map { it.accountId }
                    .toSet(),
            )
            assertEquals(listOf("a" to "1"), drafts.removed)
        }

    @Test
    fun anInFlightSourceSaveIsRetainedWhenTheDestinationFails() =
        runTest {
            val drafts = Copies()
            val answer = CompletableDeferred<Unit>()
            drafts.waitFor = "a" to answer
            val state = state(drafts)
            advanceTimeBy(DELAY + 1)
            state.chooseFrom(home)
            drafts.fail = "b"
            answer.complete(Unit)
            advanceTimeBy(DELAY + 1)
            assertEquals(setOf("a" to "1"), drafts.copies.keys)
            assertTrue(drafts.removed.isEmpty())
        }

    @Test
    fun switchingBackBeforeTheDestinationSaveKeepsTheOriginalCopy() =
        runTest {
            val drafts = Copies()
            val state = state(drafts)
            advanceTimeBy(DELAY + 1)
            state.chooseFrom(home)
            state.chooseFrom(work)
            advanceTimeBy(DELAY + 1)
            assertEquals("1", state.draft.emailId)
            assertEquals(1, drafts.writes.size)
            assertTrue(drafts.removed.isEmpty())
        }

    @Test
    fun switchingBackDuringADestinationSaveDoesNotReuseTheDeletedSourceId() =
        runTest {
            val drafts = Copies()
            val state = state(drafts)
            advanceTimeBy(DELAY + 1)
            val answer = CompletableDeferred<Unit>()
            drafts.waitFor = "b" to answer
            state.chooseFrom(home)
            advanceTimeBy(DELAY + 1)
            state.chooseFrom(work)
            answer.complete(Unit)
            runCurrent()
            drafts.fail = "a"
            advanceTimeBy(DELAY + 1)
            assertEquals(setOf("b" to "2"), drafts.copies.keys)
            assertNull(drafts.writes.last().emailId)
            assertEquals(listOf("a" to "1"), drafts.removed)
        }

    @Test
    fun sendingFromTheDestinationKeepsTheSourceUntilTheMessageWent() =
        runTest {
            val drafts = Copies()
            val state = state(drafts)
            advanceTimeBy(DELAY + 1)
            state.chooseFrom(home)
            val outgoing = assertNotNull(state.handOff())
            val draft = outgoing.ready()
            assertEquals("b", draft.accountId)
            assertNull(draft.emailId)
            assertEquals(setOf("a" to "1"), drafts.copies.keys, "The source stays while the send may still fail")
            outgoing.sent()
            assertTrue(drafts.copies.isEmpty())
            assertEquals(listOf("a" to "1"), drafts.removed)
        }

    @Test
    fun discardingBeforeTheDestinationSaveDeletesTheRetainedSource() =
        runTest {
            val drafts = Copies()
            val state = state(drafts)
            advanceTimeBy(DELAY + 1)
            state.chooseFrom(home)
            val delete = state.discard()
            advanceTimeBy(DELAY + 1)
            assertTrue(drafts.removed.isEmpty())
            delete()
            runCurrent()
            assertTrue(drafts.copies.isEmpty())
            assertEquals(listOf("a" to "1"), drafts.removed)
        }

    @Test
    fun whatFollowsTheDraftGoesToTheOtherAccountBeforeTheSourceIsDeleted() =
        runTest {
            val drafts = Copies()
            val state = state(drafts) { from, to -> drafts.removed += "${from.loginId} to ${to?.loginId}" to "moved" }
            advanceTimeBy(DELAY + 1)
            state.chooseFrom(home)
            var saved: MessageKey? = null
            state.withSaved { saved = it }
            assertEquals(MessageKey("b", "2"), saved)
            assertEquals(listOf("a to b" to "moved", "a" to "1"), drafts.removed)
        }

    @Test
    fun switchingFromWhileTheOldCopyIsLookedUpKeepsItsIdInItsAccount() =
        runTest {
            val drafts = Copies()
            val state = state(drafts)
            // A file of Work keeps the copy there after the draft moved to Home.
            val file = DraftAttachment("f", "plan.pdf", "application/pdf", 2, AttachmentBlob("a", "blob"))
            state.edit { it.copy(attachments = listOf(file)) }
            advanceTimeBy(DELAY + 1)
            state.chooseFrom(home)
            advanceTimeBy(DELAY + 1)

            val answer = CompletableDeferred<Unit>()
            drafts.lookup = answer
            state.chooseFrom(work)
            advanceTimeBy(DELAY + 1)
            state.chooseFrom(home)
            answer.complete(Unit)
            runCurrent()
            assertEquals(listOf("a" to null, "b" to null, "a" to "1"), drafts.writes.map { it.accountId to it.emailId })
        }

    @Test
    fun undoOfADiscardStillDeletesTheCopyLeftInTheOtherAccount() =
        runTest {
            val drafts = Copies()
            val state = movedWithAFile(drafts)
            state.discard()
            val resumed = state(drafts, request = state.reopeningSaved())
            resumed.edit { it.copy(attachments = listOf(file("b"))) }
            advanceTimeBy(DELAY + 1)
            assertEquals(
                setOf("b"),
                drafts.copies.values
                    .map { it.accountId }
                    .toSet(),
            )
        }

    @Test
    fun aLeftCopyTheServerCannotConfirmIsNotReplaced() =
        runTest {
            val drafts = Copies()
            val state = movedWithAFile(drafts)
            drafts.lookupFails = true
            state.chooseFrom(work)
            advanceTimeBy(DELAY + 1)
            assertNull(drafts.writes.last().emailId)
            assertTrue("a" to "1" in drafts.copies.keys)
        }

    @Test
    fun theOldCopyStaysUntilTheNewOneStoredTheFile() =
        runTest {
            val drafts = Copies()
            val state = state(drafts)
            state.edit { it.copy(attachments = listOf(file("a"))) }
            advanceTimeBy(DELAY + 1)
            val answer = CompletableDeferred<Unit>()
            drafts.waitFor = "b" to answer
            state.chooseFrom(home)
            advanceTimeBy(DELAY + 1)
            // The upload to Home ends while the save there is still on its way.
            state.edit { it.copy(attachments = listOf(file("b"))) }
            answer.complete(Unit)
            runCurrent()
            assertTrue(drafts.removed.isEmpty())
            advanceTimeBy(DELAY + 1)
            assertEquals(listOf("a" to "1"), drafts.removed)
        }

    /** A draft saved in Work, then in Home while its file is still only in Work. */
    private fun TestScope.movedWithAFile(drafts: Copies): ComposeState {
        val state = state(drafts)
        state.edit { it.copy(attachments = listOf(file("a"))) }
        advanceTimeBy(DELAY + 1)
        state.chooseFrom(home)
        advanceTimeBy(DELAY + 1)
        return state
    }

    private fun file(account: String) =
        DraftAttachment("f", "plan.pdf", "application/pdf", 2, AttachmentBlob(account, "blob"))

    private fun TestScope.state(
        drafts: DraftRepository,
        request: ComposeRequest = ComposeRequest.New("a"),
        follower: DraftFollower = DraftFollower { _, _ -> },
    ): ComposeState =
        ComposeState(
            ComposeServices(drafts, { _, _ -> emptyList() }, follower = follower),
            backgroundScope,
            request,
            ComposeOrigin("a", listOf(ComposeAccount("a", "Work"), ComposeAccount("b", "Home")), emptyList()),
            saveDelayMillis = DELAY,
        ).apply {
            if (request !is ComposeRequest.New) return@apply
            chooseFrom(work)
            edit { it.copy(subject = "Keep this", to = listOf(MailSender("Ada", "ada@example.org"))) }
        }

    private class Copies : DraftRepository {
        val copies = mutableMapOf<Pair<String, String>, Draft>()
        val writes = mutableListOf<Draft>()
        val removed = mutableListOf<Pair<String, String>>()
        var fail: String? = null
        var waitFor: Pair<String, CompletableDeferred<Unit>>? = null
        var lookup: CompletableDeferred<Unit>? = null
        var lookupFails = false

        override suspend fun identities(accountId: String): List<SendIdentity> = emptyList()

        override suspend fun save(draft: Draft): Result<String> {
            writes += draft
            if (draft.accountId == fail) {
                return Result.failure(DraftException(DraftFailure.Mail(MailFailure.ServerProblem)))
            }
            val id = writes.size.toString()
            copies[draft.accountId to id] = draft
            waitFor?.takeIf { it.first == draft.accountId }?.second?.await()
            draft.emailId?.let { copies.remove(draft.accountId to it) }
            return Result.success(id)
        }

        override suspend fun isDraft(
            accountId: String,
            emailId: String,
        ): Result<Boolean> {
            lookup?.await()
            if (lookupFails) return Result.failure(DraftException(DraftFailure.Mail(MailFailure.Unreachable)))
            return Result.success(true)
        }

        override suspend fun discard(
            accountId: String,
            emailId: String,
        ): Result<Unit> {
            removed += accountId to emailId
            copies.remove(accountId to emailId)
            return Result.success(Unit)
        }
    }

    private companion object {
        const val DELAY = 1_000L
    }
}
