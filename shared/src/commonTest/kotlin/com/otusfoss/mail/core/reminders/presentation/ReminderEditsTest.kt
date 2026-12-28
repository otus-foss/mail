package com.otusfoss.mail.core.reminders.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.messages.presentation.EditedList
import com.otusfoss.mail.core.messages.presentation.MailEdit
import com.otusfoss.mail.core.messages.presentation.MailEdits
import com.otusfoss.mail.core.messages.presentation.MoveToasts
import com.otusfoss.mail.core.messages.presentation.delete
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderReturn
import com.otusfoss.mail.testing.ADA_INBOX
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.adaServices
import com.otusfoss.mail.testing.conversationOf
import com.otusfoss.mail.testing.mailMessage
import com.otusfoss.mail.testing.noReplyReminder
import com.otusfoss.mail.testing.reminder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** What filing a mail does to its reminder, and that a refused or undone change brings it back. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReminderEditsTest {
    private val reminders = DeviceReminders(store = null)
    private val waiting = reminder("m1", Instant.parse("2026-10-16T12:00:00Z"))
    private val returned = waiting.copy(back = ReminderReturn(waiting.atMillis, inInbox = true))
    private val row =
        mailMessage("m1", location = ADA_INBOX.copy(accountId = ADA_LOGIN.id), emailId = "m1")

    @Test
    fun discardedMailLosesItsReminderUntilUndo() =
        runTest {
            reminders.set(waiting)
            val edits = edits()

            edits.shown(leaving(row, discards = true))
            assertEquals(emptyList(), kept())

            edits.reverted(leaving(row, discards = true))
            assertEquals(listOf(waiting), kept())
        }

    @Test
    fun deletingForGoodKeepsTheReplyCheckOfMailThatStays() =
        runTest {
            val check = noReplyReminder("s1", Instant.parse("2026-10-16T12:00:00Z"))
            reminders.set(waiting)
            reminders.set(check)
            val binned = row.location.copy(mailboxId = "t", mailboxRole = MailboxRole.Trash)
            val members =
                listOf(
                    ThreadMember("m1", setOf("t"), "t", mailboxRole = MailboxRole.Trash),
                    ThreadMember("s1", setOf("s"), "s", mailboxRole = MailboxRole.Sent),
                )
            // The server's answer plays no part, so the delete is never sent.
            val unsent = CoroutineScope(Job().apply { cancel() })
            val edits = MailEdits(adaServices { error("Unused") }.writer, unsent, MoveToasts(ToastState(), this))
            edits.observe(edits())

            edits.delete(NoList, listOf(row.copy(location = binned, conversation = conversationOf(members))))

            assertEquals(listOf(check), kept())
        }

    @Test
    fun aRefusedDeleteKeepsTheReminder() =
        runTest {
            reminders.set(waiting)
            val edits = edits()
            val edit = leaving(row, discards = true)

            edits.shown(edit)
            edits.settled(edit, kept = false)
            assertEquals(listOf(waiting), kept())
        }

    @Test
    fun archivingKeepsAWaitingReminderAndEndsAReturnedOne() =
        runTest {
            val edits = edits()
            reminders.set(waiting)
            edits.shown(leaving(row))
            assertEquals(listOf(waiting), kept())

            reminders.set(returned)
            edits.shown(leaving(row))
            assertEquals(emptyList(), kept())
            edits.reverted(leaving(row))
            assertEquals(listOf(returned), kept())
        }

    @Test
    fun undoLeavesANewerReminderAlone() =
        runTest {
            reminders.set(waiting)
            val edits = edits()
            edits.shown(leaving(row, discards = true))
            kept()
            val newer = waiting.copy(atMillis = waiting.atMillis + 1)
            reminders.set(newer)

            edits.reverted(leaving(row, discards = true))
            assertEquals(listOf(newer), kept())
        }

    @Test
    fun aMoveOutOfAnotherListOrOfAnotherAccountChangesNothing() =
        runTest {
            reminders.set(returned)
            val edits = edits()
            edits.shown(leaving(row, from = MailScope.Role(MailboxRole.Archive)))
            val others = row.copy(location = row.location.copy(accountId = "other"))
            edits.shown(leaving(others, discards = true))
            assertEquals(listOf(returned), kept())
        }

    @Test
    fun undoingAnotherChangeOfTheMailRestoresNothing() =
        runTest {
            val archive = MailScope.Role(MailboxRole.Archive)
            reminders.set(returned)
            val edits = edits()
            val archived = leaving(row)
            edits.shown(archived)
            edits.settled(archived, kept = true)

            edits.shown(leaving(row, from = archive))
            edits.reverted(leaving(row, from = archive))
            edits.settled(MailEdit(row, setOf(row.emailId)), kept = false)
            assertEquals(emptyList(), kept())
        }

    @Test
    fun filingTheMailAgainForgetsWhatTheFirstTimeEnded() =
        runTest {
            reminders.set(returned)
            val edits = edits()
            edits.shown(leaving(row))
            edits.shown(leaving(row))
            edits.reverted(leaving(row))
            assertEquals(emptyList(), kept())
        }

    private object NoList : EditedList {
        override val mailScope = MailScope.Inbox
        override val messages = emptyList<MailMessage>()
        override val failures = emptyFlow<String>()

        override fun refresh() = Unit

        override fun report(text: String) = Unit
    }

    private fun TestScope.edits() = ReminderEdits(reminders, this) { MailScope.Inbox }

    private suspend fun TestScope.kept(): List<Reminder> {
        runCurrent()
        return reminders.load().values.toList()
    }

    private fun leaving(
        message: MailMessage,
        from: MailScope = MailScope.Inbox,
        discards: Boolean = false,
    ) = MailEdit(message, setOf(message.emailId), leaves = from, discards = discards)
}
