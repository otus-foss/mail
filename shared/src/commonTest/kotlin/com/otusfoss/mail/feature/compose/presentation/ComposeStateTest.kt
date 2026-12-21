package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.data.DeviceDrafts
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.DraftFailure
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalMessage
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.presentation.delete
import com.otusfoss.mail.testing.FakeDrafts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ComposeStateTest {
    private fun TestScope.state(
        drafts: DraftRepository,
        request: ComposeRequest = ComposeRequest.New(),
    ) = ComposeState(
        ComposeServices(drafts, { _, _ -> emptyList() }),
        backgroundScope,
        request,
        ComposeOrigin(
            "a1",
            listOf(ComposeAccount("a1", "Work"), ComposeAccount("a2", "Home")),
            listOf("me@example.com"),
        ),
        saveDelayMillis = DELAY,
    )

    @Test
    fun editsSaveOnceTheUserPausesAndEachSaveReplacesTheLastCopy() =
        runTest {
            val drafts = FakeDrafts()
            val state = state(drafts)
            state.recipients.type(RecipientField.To, "Ada <ada@example.com>,")
            advanceTimeBy(DELAY / 2)
            state.edit { it.copy(subject = "Lunch") }
            advanceTimeBy(DELAY / 2 + 1)
            assertEquals(0, drafts.saved.size)
            advanceTimeBy(DELAY)
            assertEquals(listOf(MailSender("Ada", "ada@example.com")), drafts.saved.single().to)
            assertEquals("d1", state.draft.emailId)
            assertEquals("", state.recipients.typed.getValue(RecipientField.To))

            state.edit { it.copy(body = "Noon?") }
            state.close()
            runCurrent()
            assertEquals("d1", drafts.saved.last().emailId)
            assertEquals("d2", state.draft.emailId)
        }

    @Test
    fun leavingAnUntouchedDraftSavesNothing() =
        runTest {
            val drafts = FakeDrafts()
            val reply = ComposeRequest.Reply(original, all = false)
            val state = state(drafts, reply)
            assertFalse(state.edited)
            state.close()
            runCurrent()
            assertTrue(drafts.saved.isEmpty())
        }

    @Test
    fun discardingStopsSavingAndDeletesTheCopyOnlyOnceUndoHasPassed() =
        runTest {
            val drafts = FakeDrafts()
            val state = state(drafts)
            state.edit { it.copy(subject = "Hi") }
            advanceTimeBy(DELAY + 1)
            state.edit { it.copy(subject = "Hi there") }
            val delete = state.discard()
            state.close()
            advanceTimeBy(DELAY * 2)
            assertTrue(drafts.discarded.isEmpty())
            delete()
            runCurrent()
            assertEquals(listOf("d1"), drafts.discarded)
            assertEquals(1, drafts.saved.size)
        }

    @Test
    fun aFailedSaveShowsANoticeUntilTheNextSaveWorks() =
        runTest {
            val drafts = FakeDrafts().apply { failure = DraftFailure.NoDraftsFolder }
            val state = state(drafts)
            state.edit { it.copy(body = "Hello") }
            advanceTimeBy(DELAY + 1)
            assertEquals("This account has no Drafts folder, so the draft isn't saved.", state.notice)
            drafts.failure = null
            state.edit { it.copy(body = "Hello!") }
            advanceTimeBy(DELAY + 1)
            assertNull(state.notice)
        }

    @Test
    fun aFailedSaveKeepsTheStoredCopyForTheNextSaveToReplace() =
        runTest {
            val drafts = FakeDrafts()
            val state = state(drafts)
            state.edit { it.copy(body = "Hello") }
            advanceTimeBy(DELAY + 1)
            drafts.failure = DraftFailure.Mail(MailFailure.ServerProblem)
            state.edit { it.copy(body = "Hello!") }
            advanceTimeBy(DELAY + 1)
            assertEquals("d1", state.draft.emailId)
            drafts.failure = null
            state.close()
            runCurrent()
            assertEquals("d1", drafts.saved.last().emailId)
            assertEquals("d2", state.draft.emailId)
        }

    @Test
    fun aChangeDuringASaveLetsItFinishSoTheNextSaveReplacesItsCopy() =
        runTest {
            val answer = CompletableDeferred<Unit>()
            val drafts = FakeDrafts(answer = answer)
            val state = state(drafts)
            state.edit { it.copy(body = "Hello") }
            advanceTimeBy(DELAY + 1)
            state.edit { it.copy(body = "Hello!") }
            answer.complete(Unit)
            runCurrent()
            assertEquals("d1", state.draft.emailId)
            assertEquals("Hello!", state.draft.body)
            advanceTimeBy(DELAY + 1)
            assertEquals("d1", drafts.saved.last().emailId)
            assertEquals("d2", state.draft.emailId)
        }

    @Test
    fun aDiscardDuringASaveDeletesTheCopyThatSaveStored() =
        runTest {
            val answer = CompletableDeferred<Unit>()
            val drafts = FakeDrafts(answer = answer)
            val state = state(drafts)
            state.edit { it.copy(subject = "Hi") }
            advanceTimeBy(DELAY + 1)
            state.discard()()
            answer.complete(Unit)
            runCurrent()
            assertEquals(listOf("d1"), drafts.discarded)
            assertEquals(1, drafts.saved.size)
        }

    @Test
    fun aReplyIsSentFromTheIdentityTheOriginalWentTo() =
        runTest {
            val work = MailSender("Me", "work@example.com", "a2")
            val me = MailSender("Me", "me@example.com", "a1")
            val state = state(FakeDrafts(listOf(work, me)), ComposeRequest.Reply(original, all = false))
            state.loadIdentities()
            runCurrent()
            assertEquals(me, state.draft.from)
            assertEquals(listOf(me, work), state.identities.map { it.sender })
            assertEquals("a1", state.draft.accountId)
            assertFalse(state.edited)
        }

    @Test
    fun aResumedDraftCountsAsWrittenSoItSaves() =
        runTest {
            val drafts = FakeDrafts()
            val resumed = Draft("a1", subject = "Hi", body = "Back again")
            val state = state(drafts, ComposeRequest.Resume(resumed, ComposeRequest.New()))
            assertTrue(state.edited)
            state.close()
            runCurrent()
            assertEquals("Back again", drafts.saved.single().body)
        }

    @Test
    fun aPlainBodyKeepsItsQuotesAndMarkupCharacters() =
        runTest {
            val written = "She said \"1 < 2 & 3 > 2\""
            val resumed = Draft("a1", body = written)
            assertEquals(written, state(FakeDrafts(), ComposeRequest.Resume(resumed, ComposeRequest.New())).body.text)
        }

    @Test
    fun sendingFromAnotherAccountMovesTheDraftThere() =
        runTest {
            val drafts = FakeDrafts()
            val state = state(drafts)
            state.edit { it.copy(subject = "Hi") }
            advanceTimeBy(DELAY + 1)
            state.chooseFrom(SendIdentity("i2", MailSender("Me", "me@home.example", "a2")))
            runCurrent()
            assertTrue(drafts.discarded.isEmpty())
            advanceTimeBy(DELAY + 1)
            assertEquals("a2", drafts.saved.last().accountId)
            assertNull(drafts.saved.last().emailId)
            assertEquals(listOf("d1"), drafts.discarded)
        }

    @Test
    fun aNewMessageGetsTheSignatureOfItsAddressAndSwitchesWithIt() =
        runTest {
            val state = state(signedDrafts())
            state.loadIdentities()
            runCurrent()
            assertEquals("Work", state.signature.text)
            state.chooseFrom(signedHome)
            assertEquals("Home", state.signature.text)
            state.showSignature(false)
            assertTrue(state.signature.isEmpty)
            assertFalse(state.edited, "A signature alone is not something the user wrote")
        }

    @Test
    fun aReplyGetsNoSignatureWhileRepliesAreLeftOut() =
        runTest {
            val state =
                ComposeState(
                    ComposeServices(signedDrafts(), { _, _ -> emptyList() }),
                    backgroundScope,
                    ComposeRequest.Reply(original, all = false),
                    ComposeOrigin(
                        "a1",
                        listOf(ComposeAccount("a1", "Work")),
                        listOf("me@example.com"),
                        signatureInReplies = false,
                    ),
                )
            state.loadIdentities()
            runCurrent()
            assertFalse(state.signatureOn)
            assertTrue(state.signature.isEmpty)
        }

    @Test
    fun savingOfflineWithAnUnuploadedFileTellsTheUserItIsNotSaved() =
        runTest {
            val server = FakeDrafts().apply { failure = DraftFailure.Mail(MailFailure.Unreachable) }
            val state = state(DeviceDrafts(server, store = null))
            val file = DraftAttachment("f1", "plan.pdf", "application/pdf", 3)
            state.edit { it.copy(body = "See attached", attachments = listOf(file)) }
            advanceTimeBy(DELAY + 1)
            assertEquals(
                "You're offline. The draft is kept on this device. Files attached offline aren't saved with it.",
                state.notice,
            )

            state.edit { it.copy(attachments = listOf(file.copy(blob = AttachmentBlob("a1", "b1")))) }
            advanceTimeBy(DELAY + 1)
            assertEquals(
                "You're offline. The draft is kept on this device and saves to Drafts when you're back online.",
                state.notice,
            )
        }

    private val signedWork = SendIdentity("w", MailSender("Me", "me@example.com", "a1"), textSignature = "Work")
    private val signedHome = SendIdentity("h", MailSender("Me", "me@home.example", "a2"), textSignature = "Home")

    /** One identity in each account, each signed with its account's name. */
    private fun signedDrafts() = FakeDrafts(signed = listOf(signedWork, signedHome))

    private val original =
        OriginalMessage(
            accountId = "a1",
            emailId = "m1",
            subject = "Lunch",
            from = MailSender("Ada", "ada@example.com"),
            to = listOf(MailSender("Me", "me@example.com")),
            cc = emptyList(),
            sentLabel = "2026-10-11 12:30",
            body = "Noon?",
        )

    private companion object {
        const val DELAY = 1_000L
    }
}
