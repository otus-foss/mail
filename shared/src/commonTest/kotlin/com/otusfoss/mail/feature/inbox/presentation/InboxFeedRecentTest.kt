package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.presentation.MailEdit
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class InboxFeedRecentTest {
    @Test
    fun removingAFilterShowsTheListFromBeforeAtOnce() =
        runTest {
            val source = GatedSource()
            val state = InboxFeedState(source, this)
            state.refresh()
            runCurrent()
            source.cachedReads.single().complete(snapshot())
            source.loads.single().complete(snapshot("a", "b", "c"))
            runCurrent()
            state.query = MailQuery(filters = InboxFilters(status = ReadStatus.Unread))
            runCurrent()
            source.cachedReads.last().complete(snapshot("a"))
            source.loads.last().complete(snapshot("a"))
            runCurrent()
            state.rows.remove("c")
            state.query = MailQuery()
            assertEquals(listOf("a", "b"), state.messages.map { it.id }, "Shown before any read, without the moved row")
            runCurrent()
            assertEquals(2, source.cachedReads.size, "The device's copy is not read again")
            source.loads.last().complete(snapshot("a", "b"))
            runCurrent()
            assertEquals(listOf("a", "b"), state.messages.map { it.id })
        }

    @Test
    fun aPageOpenedAgainShowsItsListAtOnce() =
        runTest {
            val recent = RecentLists()
            recent.keep(TRASH, MailQuery(), snapshot("a", "b").messages)
            val source = GatedSource()
            val reopened = InboxFeedState(source, this, defaultScope = TRASH, recent = recent)
            assertEquals(listOf("a", "b"), reopened.messages.map { it.id }, "Before any read")
            reopened.refresh(cachedFirst = true)
            runCurrent()
            source.cachedReads.single().complete(snapshot("b"))
            runCurrent()
            assertEquals(listOf("b"), reopened.messages.map { it.id }, "The device's copy is newer")
            source.loads.single().complete(snapshot("b", "c"))
            runCurrent()
            assertEquals(listOf("b", "c"), reopened.messages.map { it.id })
            assertEquals(listOf("b", "c"), recent.of(TRASH, MailQuery())?.map { it.id })
        }

    @Test
    fun aRowThatLeavesAClosedPageDoesNotComeBackWithIt() =
        runTest {
            val recent = RecentLists()
            recent.keep(TRASH, MailQuery(), snapshot("a", "b").messages)
            recent.keep(MailScope.AllMail, MailQuery(), snapshot("a").messages)
            val inbox = InboxFeedState(GatedSource(), this, recent = recent)
            inbox.edits.shown(MailEdit(snapshot("a").messages.single(), emptySet(), leaves = TRASH))
            assertEquals(listOf("b"), recent.of(TRASH, MailQuery())?.map { it.id })
            assertEquals(listOf("a"), recent.of(MailScope.AllMail, MailQuery())?.map { it.id }, "It left only Trash")
            recent.clear()
            assertNull(recent.of(TRASH, MailQuery()))
        }

    @Test
    fun aRowFiledFromASearchIsGoneFromTheListBehindIt() =
        runTest {
            val recent = RecentLists()
            recent.keep(MailScope.Inbox, MailQuery(), snapshot("a", "b").messages)
            val source = GatedSource()
            val state = InboxFeedState(source, this, defaultScope = MailScope.AllMail, recent = recent)
            state.rows.remove("a")
            assertEquals(listOf("b"), recent.of(MailScope.Inbox, MailQuery())?.map { it.id })
            assertTrue(recent.isOutdated(MailScope.Inbox, MailQuery()), "The device's copy is read again")
        }

    @Test
    fun aRefusedMoveIsBackInTheKeptList() =
        runTest {
            val recent = RecentLists()
            recent.keep(TRASH, MailQuery(), snapshot("a", "b", "c").messages)
            val source = GatedSource()
            val state = InboxFeedState(source, this, defaultScope = TRASH, recent = recent)
            state.rows.remove("b").rollBack()
            assertEquals(listOf("a", "b", "c"), recent.of(TRASH, MailQuery())?.map { it.id })
        }

    @Test
    fun aFilterShowsTheMatchingRowsAtOnce() =
        runTest {
            val source = GatedSource()
            val state = InboxFeedState(source, this)
            state.refresh()
            runCurrent()
            source.cachedReads.single().complete(snapshot())
            source.loads.single().complete(snapshot("a", "b", "c"))
            runCurrent()
            source.narrowing = { shown -> shown.filter { it.id == "b" } }
            state.query = MailQuery(filters = InboxFilters(status = ReadStatus.Unread))
            assertEquals(listOf("b"), state.messages.map { it.id }, "Before any read")
            source.narrowing = { emptyList() }
            state.query = MailQuery(filters = InboxFilters(status = ReadStatus.Read))
            assertEquals(listOf("b"), state.messages.map { it.id }, "The list never blanks first")
            source.answerRest()
        }

    private companion object {
        val TRASH = MailScope.Role(MailboxRole.Trash)
    }
}
