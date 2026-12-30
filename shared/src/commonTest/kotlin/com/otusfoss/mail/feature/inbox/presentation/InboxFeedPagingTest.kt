package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.UnavailableAccount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class InboxFeedPagingTest {
    private val dates = DateFormatter(DateFormatPreference.YearMonthDayDashes, "en-US")
    private val offline = listOf(UnavailableAccount("ada", MailFailure.Unreachable))
    private val networkReturns = MutableStateFlow(0)

    private fun TestScope.loaded(
        source: GatedSource,
        networkReturns: MutableStateFlow<Int>? = this@InboxFeedPagingTest.networkReturns,
    ): InboxFeedState {
        val state = InboxFeedState(source, this, dates = { dates }, networkReturns = networkReturns)
        state.refresh()
        runCurrent()
        source.cachedReads.single().complete(snapshot())
        source.loads.single().complete(snapshot("a", "b", hasMore = true))
        runCurrent()
        return state
    }

    @Test
    fun theNextPageAddsToTheListAndEndsLoadingMore() =
        runTest {
            val source = GatedSource()
            val state = loaded(source)
            assertTrue(state.hasMore)
            state.loadMore()
            runCurrent()
            assertTrue(state.loadingMore)
            source.pages.single().complete(snapshot("a", "b", "c"))
            runCurrent()
            assertEquals(listOf("a", "b", "c"), state.messages.map { it.id })
            assertFalse(state.loadingMore)
            assertFalse(state.hasMore)
        }

    @Test
    fun aListTheDeviceNarrowsLoadsAFewPagesWithoutScrolling() =
        runTest {
            val source = GatedSource()
            val state = InboxFeedState(source, this)
            state.query = MailQuery(filters = InboxFilters(quick = setOf(QuickFacet.NeedsMyReply)))
            runCurrent()
            source.cachedReads.single().complete(snapshot("a"))
            source.loads.single().complete(snapshot("a", "b", hasMore = true))
            runCurrent()
            assertTrue(state.loadingMore, "The next page loads on its own")
            source.pages.single().complete(snapshot("a", "b", "c", hasMore = true))
            runCurrent()
            source.pages.last().complete(snapshot("a", "b", "c", "d"))
            runCurrent()
            assertEquals(2, source.pages.size)
            assertEquals(listOf("a", "b", "c", "d"), state.messages.map { it.id })
            assertFalse(state.loadingMore)
        }

    @Test
    fun pagesLoadOnTheirOwnOnlyUpToTheCap() =
        runTest {
            val source = GatedSource()
            val state = InboxFeedState(source, this)
            state.query = MailQuery(filters = InboxFilters(quick = setOf(QuickFacet.Conversations)))
            runCurrent()
            source.cachedReads.single().complete(snapshot())
            source.loads.single().complete(snapshot("a", hasMore = true))
            runCurrent()
            repeat(times = 10) {
                val page = source.pages.last()
                if (page.isActive) page.complete(snapshot("a", hasMore = true))
                runCurrent()
            }
            assertEquals(4, source.pages.size, "Further pages wait for scrolling")
            assertFalse(state.loadingMore)
            state.loadMore()
            runCurrent()
            assertEquals(5, source.pages.size, "Scrolling still loads the next page")
            source.pages.last().complete(snapshot("a", hasMore = true))
            runCurrent()
            assertEquals(5, source.pages.size)
        }

    @Test
    fun aListTheServerFiltersWaitsForScrolling() =
        runTest {
            val source = GatedSource()
            val state = InboxFeedState(source, this)
            state.query = MailQuery(filters = InboxFilters(account = "ada", status = ReadStatus.Unread))
            runCurrent()
            source.cachedReads.single().complete(snapshot())
            source.loads.single().complete(snapshot("a", "b", hasMore = true))
            runCurrent()
            assertTrue(source.pages.isEmpty())
            assertTrue(state.hasMore)
        }

    @Test
    fun aSecondCallWhileAPageLoadsAndACallWithoutMoreAreIgnored() =
        runTest {
            val source = GatedSource()
            val state = loaded(source)
            state.loadMore()
            state.loadMore()
            runCurrent()
            assertEquals(1, source.pages.size)
            source.pages.single().complete(snapshot("a", "b", "c"))
            runCurrent()
            state.loadMore()
            runCurrent()
            assertEquals(1, source.pages.size, "Nothing more is on the server")
        }

    @Test
    fun aPageThatArrivesAfterTheScopeChangedIsDropped() =
        runTest {
            val source = GatedSource()
            val state = loaded(source)
            state.loadMore()
            runCurrent()
            state.show(MailScope.Folders(setOf(MailScope.Folder("ada", "l"))))
            assertFalse(state.loadingMore)
            source.pages.single().complete(snapshot("a", "b", "c"))
            runCurrent()
            assertEquals(emptyList(), state.messages)
            source.cachedReads.last().complete(snapshot())
            source.loads.last().complete(snapshot("later"))
            runCurrent()
            assertEquals(listOf("later"), state.messages.map { it.id })
        }

    @Test
    fun aPageKeepsAMoveTheServerHasNotConfirmed() =
        runTest {
            val source = GatedSource()
            val state = loaded(source)
            state.rows.remove("a")
            state.loadMore()
            runCurrent()
            source.pages.single().complete(snapshot("a", "b", "c"))
            runCurrent()
            assertEquals(listOf("b", "c"), state.messages.map { it.id })
        }

    @Test
    fun noPageLoadsWhileARefreshRuns() =
        runTest {
            val source = GatedSource()
            val state = loaded(source)
            state.refresh()
            state.loadMore()
            runCurrent()
            assertTrue(source.pages.isEmpty())
            source.loads.last().complete(snapshot("a", "b", hasMore = true))
            runCurrent()
        }

    /**
     * Asks for [pages] that all fail without a row, as a list does while its end is in view. Gives how
     * many seconds passed before each request.
     */
    private fun TestScope.failPages(
        state: InboxFeedState,
        source: GatedSource,
        pages: Int,
    ) = List(pages) {
        val start = testScheduler.currentTime
        val asked = source.pages.size
        state.loadMore()
        runCurrent()
        while (source.pages.size == asked) {
            assertTrue(state.loadingMore, "The spinner turns while the list waits")
            advanceTimeBy(1.seconds)
            runCurrent()
        }
        source.pages.last().complete(snapshot("a", "b", hasMore = true).copy(unavailable = offline))
        runCurrent()
        assertNotNull(state.notice, "The failure shows at once")
        assertFalse(state.loadingMore)
        (testScheduler.currentTime - start) / 1000
    }

    @Test
    fun aListWaitsLongerAfterEachFailedPage() =
        runTest {
            val source = GatedSource()
            val state = loaded(source)
            assertEquals(listOf<Long>(0, 0, 0, 1, 2, 4, 8, 16, 30, 30), failPages(state, source, pages = 10))
        }

    @Test
    fun aListWaitsASecondWhereTheDeviceDoesNotTellOfItsNetwork() =
        runTest {
            val source = GatedSource()
            val state = loaded(source, networkReturns = null)
            assertEquals(listOf<Long>(0, 0, 0, 1, 1, 1, 1), failPages(state, source, pages = 7))
        }

    @Test
    fun theWaitEndsWhenTheNetworkOrTheUserReturns() =
        runTest {
            val source = GatedSource()
            val state = loaded(source)
            listOf({ networkReturns.value++ }, { state.loadMore() }).forEach { comeBack ->
                failPages(state, source, pages = 6)
                val asked = source.pages.size
                state.loadMore()
                runCurrent()
                assertEquals(asked, source.pages.size)
                comeBack()
                runCurrent()
                assertEquals(asked + 1, source.pages.size)
                source.pages.last().complete(snapshot("a", "b", hasMore = true))
                runCurrent()
            }
        }

    @Test
    fun aNetworkThatReturnsDuringTheFailingRequestIsNotMissed() =
        runTest {
            val source = GatedSource()
            val state = loaded(source)
            failPages(state, source, pages = 2)
            state.loadMore()
            runCurrent()
            networkReturns.value++
            source.pages.last().complete(snapshot("a", "b", hasMore = true).copy(unavailable = offline))
            runCurrent()
            assertEquals(listOf(0L), failPages(state, source, pages = 1))
        }

    @Test
    fun aRefreshAndAPageOfAnotherAccountEndTheWaits() =
        runTest {
            val source = GatedSource()
            val state = loaded(source)
            failPages(state, source, pages = 6)
            state.loadMore()
            state.refresh()
            runCurrent()
            source.loads.last().complete(snapshot("a", "b", hasMore = true))
            runCurrent()
            assertEquals(listOf<Long>(0, 0, 0, 1), failPages(state, source, pages = 4))
            state.loadMore()
            advanceTimeBy(3.seconds)
            source.pages.last().complete(snapshot("a", "b", "c", hasMore = true).copy(unavailable = offline))
            runCurrent()
            assertEquals(listOf(0L), failPages(state, source, pages = 1))
        }
}
