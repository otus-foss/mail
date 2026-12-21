package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.testing.FakeReplyReminders
import com.otusfoss.mail.testing.OutgoingMailFixture
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A send whose reminder could not be set says so, and Retry sets only the reminder. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ReminderToastsTest : OutgoingMailFixture() {
    private val reminders = FakeReplyReminders()
    private val reminding =
        Outgoing(
            message.draft,
            ComposeRequest.Resume(draft, ComposeRequest.New(), replyWait = ReplyWait.Days(7)),
            open = { opened += it },
        )

    private fun texts() = toasts.messages.map { it.text }

    @Test
    fun retrySetsOnlyTheReminder() =
        runTest {
            hold = 0L
            reminders.fails = true
            outgoing(reminders).send(reminding)
            runCurrent()
            assertEquals(listOf("Sent, but couldn't set the reminder"), texts())
            val failed = toasts.messages.single()
            assertTrue(failed.sticky)

            reminders.fails = false
            assertNotNull(failed.action).onClick()
            runCurrent()
            assertEquals(1, reminders.set.size)
            assertEquals(1, runs.size, "The mail does not go again")
        }

    @Test
    fun aHeldMessageSaysItOnceItsUndoWindowEnds() =
        runTest {
            serverDelaySeconds = 60
            reminders.fails = true
            outgoing(reminders).send(reminding)
            runCurrent()
            val sending = toasts.messages.single()
            assertEquals("Sending…", sending.text)
            assertNotNull(sending.onClose)()
            runCurrent()
            assertEquals("Sent, but couldn't set the reminder", texts().last())
        }

    @Test
    fun undoOpensTheDraftWithItsReminder() =
        runTest {
            serverDelaySeconds = 60
            outgoing(reminders).send(reminding)
            runCurrent()
            assertNotNull(toasts.messages.single().action).onClick()
            runCurrent()
            assertEquals(ReplyWait.Days(7), (opened.single() as ComposeRequest.Resume).replyWait)
            assertTrue(reminders.set.isEmpty())
        }

    @Test
    fun aScheduledSendKeepsItsUndoAndNamesTheReminderAlone() =
        runTest {
            reminders.fails = true
            outgoing(reminders).schedule(reminding, LocalDateTime(2026, 10, 19, 8, 0))
            runCurrent()
            assertEquals(listOf("Undo", "Retry"), toasts.messages.map { it.action?.label })
            assertEquals("Couldn't set the reminder", texts().last(), "The mail has not gone yet")
        }
}
