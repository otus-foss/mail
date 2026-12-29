package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A screen the system ended comes back to rows past the first page. */
@OptIn(ExperimentalCoroutinesApi::class)
class ListPlaceTest {
    private val source = PagedSource()

    private fun TestScope.restoredTo(row: String?): InboxFeedState =
        InboxFeedState(source, this).also {
            it.place.restored = row
            it.refresh()
            runCurrent()
        }

    @Test
    fun aRowFarDownIsThereInTheFirstRowsShown() =
        runTest {
            val feed = restoredTo("m80")
            assertEquals(100, source.shownFirst)
            assertEquals(100, feed.messages.size)
            assertNull(feed.place.restored, "Later loads show what the list has")
        }

    @Test
    fun aRowOfTheFirstPageKeepsTheListShort() =
        runTest {
            assertEquals(PAGE, restoredTo("m7").messages.size)
            assertEquals(PAGE, restoredTo(null).messages.size)
        }

    @Test
    fun thePlaceIsTheLastRowTheScreenNeeds() =
        runTest {
            val feed = restoredTo("m80")
            assertNull(feed.place.last)
            feed.place.inView = { listOf("m9", "above-rows") }
            feed.place.inUse = { listOf("m60") }
            assertEquals("m60", feed.place.last)
        }

    @Test
    fun aPlaceNotYetReachedIsKept() =
        runTest {
            val feed = InboxFeedState(source, this)
            feed.place.restored = "m80"
            assertEquals("m80", feed.place.last)
        }

    @Test
    fun aSearchMatchesEveryRowTheDeviceHas() =
        runTest {
            val feed = InboxFeedState(source, this)
            feed.show(MailScope.AllMail, InboxSearch(query = "m90"))
            runCurrent()
            assertEquals(100, feed.messages.size)
        }

    @Test
    fun aClosedSearchLeavesTheListShort() =
        runTest {
            val feed = InboxFeedState(source, this)
            feed.show(null, InboxSearch(query = "m90"))
            runCurrent()
            assertEquals(100, feed.messages.size)
            feed.show(null)
            feed.refresh()
            runCurrent()
            assertEquals(PAGE, feed.messages.size)
        }

    @Test
    fun aNotifiedMessagePastTheFirstPageOpens() =
        runTest {
            val feed = InboxFeedState(source, this)
            val opened = async { feed.openListing("ada", "m80", reminder = null) { false } }
            repeat(3) {
                runCurrent()
                // Outside a composition nothing tells snapshotFlow that the feed loaded.
                Snapshot.sendApplyNotifications()
            }
            runCurrent()
            assertEquals("m80", opened.getCompleted()?.id)
        }

    /** 100 rows on the device, of which a list starts with [PAGE]. */
    private class PagedSource : MailSource {
        private val rows =
            (1..100).map { n ->
                feedMessage("m$n").let { it.copy(location = it.location.copy(accountId = "ada"), emailId = it.id) }
            }
        private var whole = false
        var shownFirst: Int? = null

        override fun showWhole(
            scope: MailScope,
            query: MailQuery,
            on: Boolean,
        ) {
            whole = on
        }

        private fun shown() = if (whole) InboxSnapshot(rows) else InboxSnapshot(rows.take(PAGE), hasMore = true)

        override suspend fun messages(scope: MailScope): InboxSnapshot = shown()

        override suspend fun cached(
            scope: MailScope,
            query: MailQuery,
        ): InboxSnapshot = shown().also { shownFirst = it.messages.size }
    }

    private companion object {
        const val PAGE = 50
    }
}
