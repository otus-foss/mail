package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.text.TYPING_PAUSE_MILLIS
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.UnavailableAccount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The feed of a page with a search of its own, as a saved view with a text has. */
@OptIn(ExperimentalCoroutinesApi::class)
class InboxFeedOwnSearchTest {
    private val source = GatedSource()
    private val plans = InboxSearch(query = "plans")
    private val recent = RecentLists()
    private val dates = DateFormatter(DateFormatPreference.YearMonthDayDashes, "en-US")

    private fun viewTest(test: suspend TestScope.() -> Unit) =
        runTest {
            try {
                test()
            } finally {
                source.answerRest()
            }
        }

    /** The page of a view, opened with [listed] in its list and [found] by the server. */
    private fun TestScope.opened(
        listed: InboxSnapshot,
        found: InboxSnapshot,
    ): InboxFeedState {
        val feed = InboxFeedState(source, this, dates = { dates }, recent = recent, ownSearch = plans)
        feed.refresh()
        feed.show(null, plans)
        runCurrent()
        source.cachedReads.last().complete(snapshot())
        source.loads.last().complete(listed)
        answerSearch(found)
        return feed
    }

    private fun TestScope.answerSearch(found: InboxSnapshot) {
        advanceTimeBy(TYPING_PAUSE_MILLIS)
        runCurrent()
        source.searches.last().complete(found)
        runCurrent()
    }

    private fun TestScope.answerList(listed: InboxSnapshot) {
        runCurrent()
        source.loads.last().complete(listed)
        runCurrent()
    }

    private val InboxFeedState.ids get() = messages.map { it.id }

    @Test
    fun theListLoadsAndTheServerSearchesOnce() =
        viewTest {
            val feed = opened(snapshot("a"), snapshot("a", "old"))
            assertEquals(listOf("a", "old"), feed.ids)
            assertEquals(setOf("email:a", "email:old"), feed.found?.threads)
            assertEquals(1, source.loads.size)
            assertEquals(listOf(plans to 50), source.searched)
            assertTrue(feed.showsOwnMail)
            assertFalse(feed.loading)
        }

    @Test
    fun theListShowsBeforeTheServerFindsMore() =
        viewTest {
            val feed = InboxFeedState(source, this, ownSearch = plans)
            feed.refresh()
            runCurrent()
            source.cachedReads.last().complete(snapshot("kept"))
            runCurrent()
            assertEquals(listOf("kept"), feed.ids)
            source.loads.last().complete(snapshot("a"))
            runCurrent()
            assertEquals(listOf("a"), feed.ids)
            assertTrue(feed.loading, "The search has not answered")
        }

    @Test
    fun aRefreshDropsWhatLeftTheListAndTheAnswer() =
        viewTest {
            val feed = opened(snapshot("a", "b"), snapshot("a", "old", "older"))
            feed.refresh()
            answerList(snapshot("b"))
            assertEquals(listOf("b", "a", "old", "older"), feed.ids, "The last answer stays until the next one")
            answerSearch(snapshot("old"))
            assertEquals(listOf("b", "old"), feed.ids)
        }

    @Test
    fun anUnreachableServerIsNamedOnceAndHidesNothing() =
        viewTest {
            val feed = opened(snapshot("a"), snapshot("old"))
            val away = InboxSnapshot(emptyList(), listOf(UnavailableAccount("Ada", MailFailure.Unreachable)))
            feed.refresh()
            answerList(away.copy(messages = snapshot("a").messages))
            answerSearch(away)
            assertEquals(listOf("a", "old"), feed.ids)
            assertEquals(setOf("email:old"), feed.found?.threads)
            assertNotNull(feed.notice)
        }

    @Test
    fun aServerThatCannotSearchLeavesTheListAsItWas() =
        viewTest {
            val refused = InboxSnapshot(emptyList(), listOf(UnavailableAccount("Ada", MailFailure.ServerProblem)))
            val feed = opened(snapshot("a", hasMore = true), refused)
            assertEquals(listOf("a"), feed.ids)
            assertNull(feed.notice)
            assertTrue(feed.hasMore)
        }

    @Test
    fun scrollingAsksForFoundMailFirstAndThenForTheList() =
        viewTest {
            val feed = opened(snapshot("a", hasMore = true), snapshot("b", hasMore = true))
            feed.loadMore()
            runCurrent()
            assertEquals(listOf(50, 100), source.searched.map { it.second })
            assertTrue(source.pages.isEmpty())
            source.searches.last().complete(snapshot("b", "c"))
            runCurrent()
            assertTrue(feed.hasMore, "The list has more")
            feed.loadMore()
            runCurrent()
            source.pages.single().complete(snapshot("a", "d"))
            runCurrent()
            assertEquals(setOf("a", "b", "c", "d"), feed.ids.toSet())
            assertFalse(feed.hasMore)
        }

    @Test
    fun aFilterAsksBothAgain() =
        viewTest {
            val feed = opened(snapshot("a"), snapshot("old"))
            feed.query = MailQuery(filters = InboxFilters(status = ReadStatus.Unread))
            answerList(snapshot("unread"))
            answerSearch(snapshot("old unread"))
            assertEquals(listOf("unread", "old unread"), feed.ids)
        }

    @Test
    fun aTypedSearchKeepsTheListAndGoingBackShowsItAgain() =
        viewTest {
            val feed = opened(snapshot("a"), snapshot("old"))
            feed.show(null, InboxSearch(query = "lake"))
            answerSearch(snapshot("lake"))
            assertEquals(listOf("a", "old", "lake"), feed.ids)
            assertFalse(feed.showsOwnMail)
            feed.show(null, plans)
            answerSearch(snapshot("old"))
            assertEquals(listOf("a", "old"), feed.ids)
        }

    @Test
    fun onlyTheListIsKeptForPagesOfTheSameMail() =
        viewTest {
            opened(snapshot("a"), snapshot("old")).refresh()
            answerList(snapshot("a"))
            assertEquals(listOf("a"), recent.of(MailScope.Inbox, MailQuery())?.map { it.id })
        }
}
