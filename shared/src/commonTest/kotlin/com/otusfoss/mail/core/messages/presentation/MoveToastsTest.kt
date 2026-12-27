package com.otusfoss.mail.core.messages.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.core.settings.presentation.label
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MoveToastsTest {
    private val trash = MoveTarget("t", listOf("Trash"), MailboxRole.Trash)
    private val clients = MoveTarget("c", listOf("Clients"))

    @Test
    fun namesTheMoveByWhereTheMailWent() {
        assertEquals("Email deleted", movedText(trash, 1))
        assertEquals("3 emails archived", movedText(MoveTarget("a", listOf("Archive"), MailboxRole.Archive), 3))
        assertEquals("Email marked as spam", movedText(MoveTarget("s", listOf("Spam"), MailboxRole.Junk), 1))
        assertEquals("Moved to Clients", movedText(clients, 1))
        assertEquals("2 emails moved to Clients", movedText(clients, 2))
    }

    @Test
    fun repeatedMovesCountUpInOneToastAndUndoThemAll() =
        runTest {
            val toasts = ToastState()
            val moves = MoveToasts(toasts, this)
            val undone = mutableListOf<Int>()
            (1..3).forEach { n -> moves.moved(trash) { undone += n } }
            moves.moved(clients) { undone += 4 }
            assertEquals(listOf<Any>(MailboxRole.Trash, null to clients.folderId), toasts.messages.map { it.group })
            val deleted = toasts.messages.first()
            assertEquals("3 emails deleted", deleted.text)
            deleted.action?.onClick?.invoke()
            runCurrent()
            assertEquals(listOf(1, 2, 3), undone)
        }

    @Test
    fun archivedMailCountsUpAsOneWhicheverFolderTookIt() {
        val toasts = ToastState()
        val moves = MoveToasts(toasts, CoroutineScope(Job()))
        moves.moved(MoveTarget("ada-archive", listOf("Archive"), MailboxRole.Archive)) {}
        moves.moved(MoveTarget("put-away", listOf("Archive"), MailboxRole.Archive)) {}

        assertEquals("2 emails archived", toasts.messages.single().text)
    }

    @Test
    fun foldersOfTwoAccountsWithOneIdCountApart() {
        val toasts = ToastState()
        val moves = MoveToasts(toasts, CoroutineScope(Job()))
        moves.moved(MoveTarget("c", listOf("Work")), accountId = "ada") {}
        moves.moved(MoveTarget("c", listOf("Home")), accountId = "grace") {}

        assertEquals(listOf("Moved to Work", "Moved to Home"), toasts.messages.map { it.text })
    }

    @Test
    fun aNewToastStartsCountingAgain() {
        val toasts = ToastState()
        val moves = MoveToasts(toasts, CoroutineScope(Job()))
        moves.moved(trash) {}
        toasts.messages
            .single()
            .action
            ?.onClick
            ?.invoke()
        moves.moved(trash) {}
        assertEquals("Email deleted", toasts.messages.single().text)
    }

    @Test
    fun marksOfOneKindCountTheirMessagesInOneToast() =
        runTest {
            val toasts = ToastState()
            val moves = MoveToasts(toasts, this)
            val undone = mutableListOf<Int>()
            moves.marked(MessageFlag.Read, on = true, count = 2) { undone += 1 }
            moves.marked(MessageFlag.Read, on = true, count = 3) { undone += 2 }
            moves.marked(MessageFlag.Flagged, on = true, count = 1) { undone += 3 }
            assertEquals(listOf("5 emails marked as read", "Email flagged"), toasts.messages.map { it.text })
            toasts.messages
                .first()
                .action
                ?.onClick
                ?.invoke()
            runCurrent()
            assertEquals(listOf(1, 2), undone)
        }

    @Test
    fun aFailureStaysWithRetry() =
        runTest {
            val toasts = ToastState()
            var retried = 0
            MoveToasts(toasts, this).failed("Couldn't flag 2 emails") { retried++ }
            val toast = toasts.messages.single()
            assertTrue(toast.sticky)
            assertEquals("Retry", toast.action?.label)
            toast.action?.onClick?.invoke()
            runCurrent()
            assertEquals(1, retried)
        }
}
