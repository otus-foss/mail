package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.InboxStorageException
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class InboxFeedStateTest {
    @Test
    fun storageFailurePreservesMessagesAndRetryClearsTheError() =
        runTest {
            val message = message("a")
            var fail = false
            val source =
                mailSourceOf {
                    if (fail) throw InboxStorageException(IllegalStateException("read failed"))
                    InboxSnapshot(listOf(message))
                }
            val state = InboxFeedState(source, this)
            state.refresh()
            runCurrent()
            fail = true
            state.refresh()
            runCurrent()
            assertEquals(listOf(message), state.messages)
            assertNotNull(state.notice)
            assertFalse(state.loading)
            fail = false
            state.refresh()
            runCurrent()
            assertNull(state.notice)
            assertFalse(state.loading)
        }

    @Test
    fun aShownScopeReplacesThePagesMailUntilItIsDropped() =
        runTest {
            val requested = mutableListOf<MailScope>()
            val source =
                mailSourceOf { scope ->
                    requested += scope
                    InboxSnapshot(listOf(message(if (scope == MailScope.Inbox) "inbox" else "later")))
                }
            val later = MailScope.Folders(setOf(MailScope.Folder("ada", "l")))
            val state = InboxFeedState(source, this)
            state.refresh()
            runCurrent()
            state.show(later)
            assertEquals(emptyList(), state.messages, "The inbox's mail leaves before the folder loads")
            runCurrent()
            assertEquals(listOf("later"), state.messages.map { it.id })
            state.show(later)
            state.refresh()
            runCurrent()
            state.show(null)
            runCurrent()
            assertEquals(listOf("inbox"), state.messages.map { it.id })
            assertEquals(listOf(MailScope.Inbox, later, later, MailScope.Inbox), requested)
        }

    @Test
    fun aPartialAnswerToANewFilterDropsTheRowsOfTheOldOne() =
        runTest {
            val source = GatedSource()
            val new = feedMessage("new").copy(received = ReceivedAt("2026-10-02", "12:00"))
            val feed = InboxFeedState(source, this)
            feed.refresh()
            runCurrent()
            source.loads.last().complete(InboxSnapshot(listOf(new, feedMessage("older"))))
            runCurrent()
            feed.query = MailQuery(filters = InboxFilters(status = ReadStatus.Unread))
            runCurrent()
            source.loads.last().complete(InboxSnapshot(listOf(new), hasMore = true))
            runCurrent()
            val shown = feed.messages.map { it.id }
            // Answered before asserting, so that a failure ends the test instead of leaving it waiting.
            source.answerRest()
            assertEquals(listOf("new"), shown)
        }

    private fun message(
        id: String,
        role: MailboxRole = MailboxRole.Inbox,
    ) = MailMessage(
        id,
        MailSender("Ada", "ada@example.org"),
        "Subject",
        "Body",
        ReceivedAt("2026-10-01", "12:00"),
        MailLocation(role.title, "Ada", mailboxRole = role),
    )

    @Test
    fun refreshCancelsThePreviousRequestWithoutReportingAnError() =
        runTest {
            var calls = 0
            var cancelled = false
            val source =
                mailSourceOf {
                    if (++calls == 1) {
                        try {
                            awaitCancellation()
                        } finally {
                            cancelled = true
                        }
                    }
                    InboxSnapshot(emptyList())
                }
            val state = InboxFeedState(source, this)
            state.refresh()
            runCurrent()
            state.refresh()
            runCurrent()
            assertEquals(true, cancelled)
            assertNull(state.notice)
            assertFalse(state.loading)
        }

    @Test
    fun showingThePageScopeBeforeAnyLoadLoadsNothing() =
        runTest {
            val loaded = mutableListOf<MailScope>()
            val source =
                mailSourceOf { scope ->
                    loaded += scope
                    InboxSnapshot(emptyList())
                }
            val state = InboxFeedState(source, this)
            state.show(null)
            runCurrent()
            assertEquals(emptyList(), loaded)
        }

    @Test
    fun anOldRequestCannotPublishMessagesOrEndTheNewRequestsLoadingState() =
        runTest {
            val old = CompletableDeferred<InboxSnapshot>()
            val next = CompletableDeferred<InboxSnapshot>()
            val source =
                mailSourceOf { scope ->
                    withContext(NonCancellable) { if (scope == MailScope.Inbox) old.await() else next.await() }
                }
            val state = InboxFeedState(source, this)
            state.refresh()
            runCurrent()
            state.show(MailScope.Folder("ada", "r"))
            runCurrent()
            old.complete(InboxSnapshot(listOf(message("old"))))
            runCurrent()
            assertTrue(state.loading)
            assertTrue(state.messages.isEmpty())
            next.complete(InboxSnapshot(listOf(message("new"))))
            runCurrent()
            assertEquals(listOf("new"), state.messages.map { it.id })
            assertFalse(state.loading)
        }

    @Test
    fun aFailedRemovalCannotRestoreMailInsideAnotherFolder() =
        runTest {
            val source =
                mailSourceOf { scope ->
                    InboxSnapshot(listOf(message(if (scope == MailScope.Inbox) "inbox" else "folder")))
                }
            val state = InboxFeedState(source, this)
            state.refresh()
            runCurrent()
            val undo = state.rows.remove("inbox")
            assertTrue(state.messages.isEmpty())
            undo.rollBack()
            assertEquals(listOf("inbox"), state.messages.map { it.id })
            val oldUndo = state.rows.remove("inbox")
            state.show(MailScope.Folder("ada", "r"))
            runCurrent()
            oldUndo.rollBack()
            assertEquals(listOf("folder"), state.messages.map { it.id })
        }
}
