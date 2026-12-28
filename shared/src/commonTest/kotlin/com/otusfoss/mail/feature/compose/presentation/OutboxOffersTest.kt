package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.messages.data.DeviceDrafts
import com.otusfoss.mail.core.messages.data.FakeDraftServer
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.DraftSender
import com.otusfoss.mail.core.messages.domain.SendFailure
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.core.messages.domain.WaitingDraftStore
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.compose.domain.MailOutbox
import com.otusfoss.mail.feature.compose.domain.OutboxProblem
import com.otusfoss.mail.feature.compose.domain.OutboxServer
import com.otusfoss.mail.feature.compose.domain.OutboxStore
import com.otusfoss.mail.testing.DAY_FIRST
import com.otusfoss.mail.testing.OutgoingMailFixture
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.days

/** What the outbox keeps and offers when no page or toast of the message is left. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class OutboxOffersTest : OutgoingMailFixture() {
    private val memory = InMemoryStringMapStore()

    private fun outbox(through: DraftSender = sender) =
        MailOutbox(
            DeviceStore(memory, OutboxStore),
            OutboxServer(through, checker, scheduled),
            io = EmptyCoroutineContext,
        )

    private fun TestScope.start(outbox: MailOutbox) {
        OutgoingMail(
            backgroundScope,
            toasts,
            scheduled,
            outbox,
            { DAY_FIRST },
            { NOW },
        ) { hold }.resume { opened += it }
        runCurrent()
    }

    /** The device held it for Undo and the app closed during the window. */
    @Test
    fun aMessageTheServerRefusesAtTheNextStartSaysSo() =
        runTest {
            outbox().add(draft, null, due = NOW)

            failure = SendFailure.Recipients
            start(outbox())

            assertEquals(1, runs.size, "The start tried to send it")
            assertEquals(listOf("Couldn't send"), toasts.messages.map { it.text })
        }

    /** The background job ran the outbox, and the user opens the app in the process that run left alive. */
    @Test
    fun aMessageRefusedInABackgroundRunIsOfferedWhenTheAppOpensInTheSameProcess() =
        runTest {
            val outbox = outbox()
            outbox.add(draft, null, due = NOW)

            failure = SendFailure.Recipients
            outbox.resume()
            assertEquals(1, runs.size, "The background run tried to send it")

            start(outbox)
            assertEquals(listOf(OutboxProblem.Refused), outboxProblems(), "The message still waits for the user")
            assertEquals(listOf("Couldn't send"), toasts.messages.map { it.text })
            assertEquals(1, runs.size, "A refused message does not go again by itself")
        }

    @Test
    fun aMessageSentWhileASaveRunsIsKeptAtOnce() =
        runTest {
            sendWhileSaving(CompletableDeferred())
            // The app closes before the save ends, and the next start finds the message.
            outbox(recorded).resume()
            assertEquals(listOf<String?>("d1"), sentCopies)
        }

    @Test
    fun aMessageSentWhileASaveRunsReplacesTheCopyThatSaveStored() =
        runTest {
            val saved = CompletableDeferred<Unit>()
            sendWhileSaving(saved)
            assertEquals(emptyList(), sentCopies)
            saved.complete(Unit)
            runCurrent()
            assertEquals(listOf<String?>("d2"), sentCopies)
        }

    @Test
    fun anOpenedRefusalIsKeptOnTheDeviceBeforeItLeavesTheOutbox() =
        runTest {
            failure = SendFailure.Recipients
            val store = DeviceStore(InMemoryStringMapStore(), WaitingDraftStore)
            val waiting = DeviceDrafts(FakeDraftServer(), store, io = EmptyCoroutineContext)
            val outbox =
                MailOutbox(
                    DeviceStore(memory, OutboxStore),
                    OutboxServer(sender, checker, scheduled),
                    io = EmptyCoroutineContext,
                    drafts = waiting.outbox,
                )
            outbox.add(draft.copy(emailId = null), null, due = NOW)
            start(outbox)
            assertNotNull(toasts.messages.single().action).onClick()
            runCurrent()

            val opened = (opened.single() as ComposeRequest.Resume).draft
            assertEquals(
                opened.emailId,
                waiting.list
                    .waiting("a1")
                    .single()
                    .id,
            )
            assertEquals(emptyList(), outboxProblems())
        }

    @Test
    fun aRefusedScheduledMessageOpensWithItsTime() =
        runTest {
            val later = NOW + 1.days
            failure = SendFailure.Recipients
            outbox().send(outbox().add(draft, null, due = NOW, sendAt = later))
            start(outbox())
            assertNotNull(toasts.messages.single().action).onClick()
            runCurrent()

            val zone = TimeZone.currentSystemDefault()
            assertEquals(later.toLocalDateTime(zone), (opened.single() as ComposeRequest.Resume).sendAt)
        }

    @Test
    fun undoStaysWrittenDownWhenTheAppEndsBeforeTheServerAnswers() =
        runTest {
            serverDelaySeconds = 60
            val answer = CompletableDeferred<Unit>()
            val process = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val slow =
                DraftSender { _, _, time ->
                    runs += time
                    answer.await()
                    Result.success(SentMessage("a1", "e9", "s1"))
                }
            OutgoingMail(process, toasts, scheduled, outbox(slow), { DAY_FIRST }) { hold }.send(message)
            runCurrent()
            assertNotNull(toasts.messages.single().action).onClick()
            runCurrent()
            process.cancel()
            runCurrent()

            outbox().resume()
            assertEquals(1, runs.size, "Only the hold that was already on its way")
            assertEquals(emptyList(), outboxProblems())
        }

    private val sentCopies = mutableListOf<String?>()

    /** Sends the draft stored as `d1` while the save that stores it as `d2` waits for [saved]. */
    private fun TestScope.sendWhileSaving(saved: CompletableDeferred<Unit>) {
        val slow =
            OutgoingDraft(
                ready = {
                    saved.await()
                    draft.copy(emailId = "d2")
                },
                answered = null,
                sent = {},
                atSend = draft,
            )
        OutgoingMail(backgroundScope, toasts, scheduled, outbox(recorded), { DAY_FIRST }) { 0L }
            .send(Outgoing(slow, message.reopen, open = {}))
        runCurrent()
    }

    private val recorded =
        DraftSender { mail, _, _ ->
            sentCopies += mail.emailId
            Result.success(SentMessage("a1", "e9", "s1"))
        }

    private fun outboxProblems() =
        OutboxStore.ENTRIES
            .of(memory.saved)
            .orEmpty()
            .map { it.problem }
}
