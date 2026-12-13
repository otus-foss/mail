package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.SendCancel
import com.otusfoss.mail.core.messages.domain.SendTime
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.testing.OutgoingMailFixture
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Send now and Cancel send on a scheduled mail act on its copy only once the scheduled send is stopped. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ScheduledChangesTest : OutgoingMailFixture() {
    private val held = SentMessage("a1", "d1", "s1")
    private var filings = 0

    @Test
    fun aStoppedSendGoesAtOnce() =
        runTest {
            changes().sendNow(held, copy())
            advanceTimeBy(HOLD + 1)
            assertEquals(listOf(held), cancelled)
            assertEquals(listOf<SendTime>(SendTime.Now), runs)
        }

    @Test
    fun aSendThatStillWaitsOffersRetryUntilTheUserActs() =
        runTest {
            cancelOutcome = SendCancel.Waiting
            changes().sendNow(held, copy())
            runCurrent()
            assertTrue(runs.isEmpty(), "The scheduled send still goes, so the copy must not go too")
            val toast = toasts.messages.single()
            assertEquals(COULD_NOT_CHANGE, toast.text)
            assertTrue(toast.sticky)

            cancelOutcome = SendCancel.Stopped
            assertNotNull(toast.action).onClick()
            advanceTimeBy(HOLD + 1)
            assertEquals(listOf(held), cancelled)
            assertEquals(1, runs.size)
        }

    @Test
    fun aMailThatWentIsFiledInSentAndNotSentAgain() =
        runTest {
            cancelOutcome = SendCancel.Final
            changes().sendNow(held, copy())
            runCurrent()
            assertTrue(runs.isEmpty())
            assertEquals(ALREADY_SENT, toasts.messages.single().text)
            assertEquals(listOf("a1"), filedSent)
            assertEquals(1, filings, "Open lists show it in Sent")
        }

    @Test
    fun aSendTheServerCannotPlaceIsNotSentAgain() =
        runTest {
            cancelOutcome = SendCancel.Unknown
            changes().sendNow(held, copy())
            runCurrent()
            assertTrue(runs.isEmpty())
            assertEquals(NOT_CONFIRMED, toasts.messages.single().text)
        }

    @Test
    fun cancelSendLeavesTheCopyUnsentAndUndoSchedulesItAgain() =
        runTest {
            val at = LocalDateTime(2026, 10, 20, 8, 0)
            changes().cancel(held, copy(), at)
            runCurrent()
            assertEquals(listOf(held), cancelled)
            assertTrue(runs.isEmpty(), "Nothing goes")
            assertEquals(1, filings, "Open lists move it from Scheduled to Drafts")
            val toast = toasts.messages.single()
            assertEquals(SEND_CANCELED, toast.text)

            assertNotNull(toast.action).onClick()
            runCurrent()
            assertEquals(1, runs.size)
            assertTrue(runs.single() != SendTime.Now, "Undo schedules it for its time again")
        }

    @Test
    fun cancelSendThatStillWaitsOffersRetry() =
        runTest {
            cancelOutcome = SendCancel.Waiting
            changes().cancel(held, copy(), LocalDateTime(2026, 10, 20, 8, 0))
            runCurrent()
            assertEquals(0, filings)
            val toast = toasts.messages.single()
            assertEquals(COULD_NOT_CHANGE, toast.text)

            cancelOutcome = SendCancel.Stopped
            assertNotNull(toast.action).onClick()
            runCurrent()
            assertEquals(listOf(held), cancelled)
            assertEquals(1, filings)
        }

    private fun TestScope.changes() = ScheduledChanges(backgroundScope, toasts, scheduled, outgoing())

    private fun copy() =
        Outgoing(
            OutgoingDraft(ready = { draft }, answered = null, sent = {}),
            ComposeRequest.Resume(draft, ComposeRequest.New("a1")),
            filed = { filings++ },
            open = { opened += it },
        )
}
