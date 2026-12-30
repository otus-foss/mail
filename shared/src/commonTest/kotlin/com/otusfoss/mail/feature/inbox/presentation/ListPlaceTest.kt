package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.domain.UnavailableAccount
import com.otusfoss.mail.testing.conversationOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A screen the system ended comes back to rows past the first page. */
@OptIn(ExperimentalCoroutinesApi::class)
class ListPlaceTest {
    private val source = PagedSource()

    private val dates = DateFormatter(DateFormatPreference.YearMonthDayDashes, "en-US")

    private fun TestScope.restoredTo(row: String?): InboxFeedState =
        InboxFeedState(source, this, dates = { dates }).also {
            it.place.restored = row
            it.refresh()
            runCurrent()
        }

    @Test
    fun aRowFarDownIsThereInTheFirstRowsShown() =
        runTest {
            val feed = restoredTo("ada/m80")
            assertEquals(100, source.shownFirst)
            assertEquals(100, feed.messages.size)
            assertNull(feed.place.restored, "Later loads show what the list has")
        }

    @Test
    fun aRowOfTheFirstPageKeepsTheListShort() =
        runTest {
            assertEquals(PAGE, restoredTo("ada/m8").messages.size)
            assertEquals(PAGE, restoredTo(null).messages.size)
        }

    @Test
    fun thePlaceIsTheLastRowTheScreenNeeds() =
        runTest {
            val feed = restoredTo("ada/m80")
            assertNull(feed.place.last)
            feed.place.inView = { listOf("bo/m9", "above-rows") }
            feed.place.inUse = { listOf("bo/m61") }
            assertEquals("bo/m61", feed.place.last)
        }

    @Test
    fun aPlaceNotYetReachedIsKept() =
        runTest {
            val feed = InboxFeedState(source, this)
            feed.place.restored = "ada/m80"
            assertEquals("ada/m80", feed.place.last)
        }

    @Test
    fun aRowTheDeviceLacksLeavesTheListShort() =
        runTest {
            // "ada" has no m81: that is mail of "bo" in the merged list.
            val feed = restoredTo("ada/m81")
            assertEquals(PAGE, feed.messages.size)
            feed.refresh()
            runCurrent()
            assertEquals(PAGE, feed.messages.size)
        }

    @Test
    fun anOlderMailOfAConversationFarDownIsReached() =
        runTest { assertEquals(100, restoredTo("ada/older").messages.size) }

    @Test
    fun aRestoreOverADroppedConnectionKeepsTheRow() =
        runTest {
            source.offline = true
            assertEquals(PAGE, restoredTo("bo/gone").messages.size, "No row to reach, so no more rows")
            assertEquals(100, restoredTo("bo/m81").messages.size)
        }

    @Test
    fun aRestoreInASavedSearchLeavesItsListWhole() =
        runTest {
            val feed = InboxFeedState(source, this, ownSearch = InboxSearch(query = "m"))
            feed.place.restored = "ada/gone"
            feed.refresh()
            runCurrent()
            assertEquals(100, feed.messages.size)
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
            assertEquals("ada/m80", opened(feed, "m80")?.id)
        }

    @Test
    fun aNotifiedMessageTheDeviceLacksLeavesTheListShort() =
        runTest {
            val feed = InboxFeedState(source, this)
            assertNull(opened(feed, "gone"))
            assertEquals(PAGE, feed.messages.size)
        }

    private fun TestScope.grown(ownSearch: InboxSearch? = null): InboxFeedState {
        val feed = InboxFeedState(PagedSource(count = 300), this, ownSearch = ownSearch)
        feed.place.restored = "ada/m280"
        feed.refresh()
        runCurrent()
        assertEquals(300, feed.messages.size)
        return feed
    }

    @Test
    fun aGrownListAtTheTopStartsAgainWithItsFirstPage() =
        runTest {
            val feed = grown()
            feed.place.atTop = { true }
            feed.refresh()
            assertEquals(PAGE, feed.messages.size, "Rows leave as the refresh starts, never under a later scroll")
            runCurrent()
            assertEquals(PAGE, feed.messages.size)
        }

    @Test
    fun aGrownListKeepsItsRowsWhileTheScreenNeedsThem() =
        runTest {
            val scrolledOrUnderAPill = grown()
            val scrolled = grown().also { it.place.inView = { listOf("bo/m9") } }
            val open = grown().also { it.place.inUse = { listOf("bo/m9") } }
            val savedSearch = grown(InboxSearch(query = "m"))
            listOf(scrolled, open, savedSearch).forEach { it.place.atTop = { true } }
            listOf(scrolledOrUnderAPill, scrolled, open, savedSearch).forEach {
                it.refresh()
                runCurrent()
                assertEquals(300, it.messages.size)
            }
        }

    @Test
    fun aRemovalTheServerHasNotTakenStaysWhenAListStartsAgain() =
        runTest {
            val feed = grown()
            feed.place.atTop = { true }
            val archive = feed.rows.remove("bo/m3")
            feed.refresh()
            assertTrue(feed.messages.none { it.id == "bo/m3" })
            runCurrent()
            assertEquals(PAGE - 1, feed.messages.size)
            // Refused: the row comes back, as it does in a list that did not start again.
            archive.rollBack()
            assertTrue(feed.messages.any { it.id == "bo/m3" })
            feed.refresh()
            runCurrent()
            assertEquals("bo/m3", feed.messages[2].id)
        }

    @Test
    fun aTappedReminderFindsItsConversationFarDownAGrownList() =
        runTest {
            val feed = grown()
            feed.place.atTop = { true }
            // The Inbox lists no sent email, so only the conversation says where this one is.
            val reminder = Reminder("ada", "sent", atMillis = 2, setMillis = 1, threadId = "t1")
            assertEquals("ada/m70", opened(feed, "sent", reminder)?.id)
        }

    private fun TestScope.opened(
        feed: InboxFeedState,
        emailId: String,
        reminder: Reminder? = null,
    ): MailMessage? {
        val opened = async { feed.openListing("ada", emailId, reminder) { false } }
        repeat(3) {
            runCurrent()
            // Outside a composition nothing tells snapshotFlow that the feed loaded.
            Snapshot.sendApplyNotifications()
        }
        runCurrent()
        return opened.getCompleted()
    }

    /**
     * 100 rows on the device in a merged list of two accounts, "ada" with the even ones and "bo" with
     * the odd ones, of which a list starts with [PAGE]. Row 70 is a conversation with an "older" mail.
     */
    private class PagedSource(
        count: Int = 100,
    ) : MailSource {
        private val rows = (1..count).map { n -> row(n, if (n % 2 == 0) "ada" else "bo") }
        var offline = false
        private var whole = false
        var shownFirst: Int? = null

        override fun showWhole(
            scope: MailScope,
            query: MailQuery,
            on: Boolean,
            fromStart: Boolean,
        ): Int? {
            val cut = fromStart && whole && rows.size > PAGE
            whole = on
            return PAGE.takeIf { cut }
        }

        /** The server has older mail than the device, so even the whole list has more. */
        private fun shown() = InboxSnapshot(if (whole) rows else rows.take(PAGE), hasMore = true)

        override suspend fun messages(scope: MailScope): InboxSnapshot =
            if (offline) {
                shown().copy(
                    unavailable = listOf(UnavailableAccount("Ada", MailFailure.Unreachable)),
                )
            } else {
                shown()
            }

        override suspend fun cached(
            scope: MailScope,
            query: MailQuery,
        ): InboxSnapshot = shown().also { shownFirst = it.messages.size }

        private fun row(
            n: Int,
            account: String,
        ): MailMessage {
            val message = feedMessage("$account/m$n")
            val members = listOf("m$n", "older").map { ThreadMember(it, setOf("i")) }
            return message.copy(
                emailId = "m$n",
                location = message.location.copy(accountId = account, mailboxIds = setOf("i")),
                conversation = conversationOf(members).takeIf { n == 70 },
            )
        }
    }

    private companion object {
        const val PAGE = 50
    }
}
