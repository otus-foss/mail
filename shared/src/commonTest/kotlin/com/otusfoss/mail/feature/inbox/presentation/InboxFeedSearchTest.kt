package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.domain.withFlag
import com.otusfoss.mail.core.text.TYPING_PAUSE_MILLIS
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.SearchableMail
import com.otusfoss.mail.feature.inbox.domain.UnavailableAccount
import com.otusfoss.mail.testing.conversationOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A feed's search: the device's mail at once, and the server's as typing pauses. */
@OptIn(ExperimentalCoroutinesApi::class)
class InboxFeedSearchTest {
    private val source = GatedSource()
    private val plans = InboxSearch(query = "plans")
    private val dates = DateFormatter(DateFormatPreference.YearMonthDayDashes, "en-US")

    /** Runs [test], then answers what it left waiting. Without that, a failure would only show as a timeout. */
    private fun searchTest(test: suspend TestScope.() -> Unit) =
        runTest {
            try {
                test()
            } finally {
                source.answerRest()
            }
        }

    /** A feed showing the inbox's [ids], with a search of all mail open for [plans]. */
    private fun TestScope.searching(vararg ids: String): InboxFeedState {
        val feed = InboxFeedState(source, this, dates = { dates })
        feed.refresh()
        runCurrent()
        source.cachedReads.single().complete(snapshot())
        source.loads.single().complete(snapshot(*ids))
        runCurrent()
        feed.show(MailScope.AllMail, plans)
        return feed
    }

    private fun TestScope.typingPauses() {
        advanceTimeBy(TYPING_PAUSE_MILLIS)
        runCurrent()
    }

    private val InboxFeedState.ids get() = messages.map { it.id }

    @Test
    fun aSearchStartsWithTheShownMailAndAddsTheDevicesThenTheServers() =
        searchTest {
            val feed = searching("a")
            assertEquals(listOf("a"), feed.ids)
            assertTrue(feed.loading)
            runCurrent()
            source.cachedReads.last().complete(snapshot("a", "kept"))
            runCurrent()
            assertEquals(listOf("a", "kept"), feed.ids)
            assertTrue(feed.loading, "The server has not answered")
            typingPauses()
            source.searches.single().complete(snapshot("a", "old"))
            runCurrent()
            assertEquals(listOf("a", "kept", "old"), feed.ids)
            assertEquals(setOf("email:a", "email:old"), feed.found?.threads)
            assertFalse(feed.loading)
            assertEquals(1, source.loads.size, "A search syncs no lists")
        }

    @Test
    fun aSearchOfAllMailLeavesOutTheShownTrash() =
        searchTest {
            val trash =
                feedMessage(
                    "binned",
                ).let { it.copy(location = it.location.copy(mailboxRole = MailboxRole.Trash)) }
            val feed = InboxFeedState(mailSourceOf { InboxSnapshot(listOf(feedMessage("a"), trash)) }, this)
            feed.refresh()
            runCurrent()
            feed.show(MailScope.AllMail, plans)
            assertEquals(listOf("a"), feed.ids)
        }

    @Test
    fun aSearchOfAllMailPlacesARemindedMailByWhenItArrived() =
        searchTest {
            val waiting =
                feedMessage(
                    "a",
                ).copy(placedBy = RowPlacement(LocalDateTime(2030, 1, 1, 9, 0), upcoming = true))
            val feed = InboxFeedState(mailSourceOf { InboxSnapshot(listOf(waiting)) }, this)
            feed.refresh()
            runCurrent()
            assertNotNull(feed.messages.single().placedBy)
            feed.show(MailScope.AllMail, plans)
            assertNull(feed.messages.single().placedBy)
        }

    @Test
    fun onlyTheLastOfQuickKeystrokesReachesTheServer() =
        searchTest {
            val feed = searching("a")
            listOf("plans l", "plans la", "plans lake").forEach {
                advanceTimeBy(TYPING_PAUSE_MILLIS / 2)
                feed.show(MailScope.AllMail, InboxSearch(query = it))
            }
            typingPauses()
            assertEquals(listOf("plans lake" to 50), source.searched.map { (search, limit) -> search.query to limit })
            assertEquals(2, source.cachedReads.size, "The device's copy is read once for the whole search")
        }

    @Test
    fun anAnswerToEarlierTextIsDropped() =
        searchTest {
            val feed = searching("a")
            typingPauses()
            feed.show(MailScope.AllMail, InboxSearch(query = "lake"))
            source.searches.single().complete(snapshot("late"))
            typingPauses()
            assertEquals(listOf("a"), feed.ids)
            assertNull(feed.found)
            assertTrue(feed.loading)
        }

    @Test
    fun scrollingASearchAsksForAPageMore() =
        searchTest {
            val feed = searching("a")
            typingPauses()
            source.searches.last().complete(snapshot("b", hasMore = true))
            runCurrent()
            assertTrue(feed.hasMore)
            feed.loadMore()
            runCurrent()
            assertTrue(feed.loadingMore)
            source.searches.last().complete(snapshot("b", "c"))
            runCurrent()
            assertEquals(listOf("a", "b", "c"), feed.ids)
            assertEquals(listOf(50, 100), source.searched.map { it.second })
            assertFalse(feed.hasMore || feed.loadingMore)
        }

    @Test
    fun closingASearchBringsThePagesOwnListBack() =
        searchTest {
            val feed = searching("a")
            typingPauses()
            source.searches.last().complete(snapshot("old"))
            runCurrent()
            feed.show(null)
            assertEquals(listOf("a"), feed.ids)
            assertNull(feed.found)
            runCurrent()
            assertEquals(2, source.loads.size, "The page's own list refreshes")
        }

    @Test
    fun aFoldersOwnSearchLeavesNoFoundMailBehind() =
        searchTest {
            val feed = InboxFeedState(source, this, defaultScope = MailScope.Folder("ada", "r"))
            feed.refresh()
            runCurrent()
            source.loads.single().complete(snapshot("a"))
            runCurrent()
            feed.show(null, plans)
            assertEquals(listOf("a"), feed.ids)
            assertFalse(feed.showsOwnMail)
            typingPauses()
            source.searches.single().complete(snapshot("old"))
            runCurrent()
            assertEquals(listOf("a", "old"), feed.ids)
            feed.show(null)
            assertEquals(listOf("a"), feed.ids)
        }

    @Test
    fun foundRowsShowEditsAndKeepThemThroughTheNextAnswer() =
        searchTest {
            val feed = searching("a")
            typingPauses()
            source.searches.last().complete(snapshot("old"))
            runCurrent()
            val read = { row: MailMessage -> row.withFlag(MessageFlag.Flagged, true) }
            feed.rows.change("old", read) { it.withFlag(MessageFlag.Flagged, false) }
            feed.show(MailScope.AllMail, InboxSearch(query = "plan"))
            typingPauses()
            source.searches.last().complete(snapshot("old"))
            runCurrent()
            assertTrue(
                feed.messages
                    .single { it.id == "old" }
                    .attributes.flagged,
            )
        }

    /** The list shows a conversation by its newest email, here a reply by somebody else than the one searched for. */
    @Test
    fun aConversationTheServerFoundBySenderShowsWhicheverAnswerComesFirst() =
        searchTest {
            val fromGrace = InboxSearch(senders = setOf("grace@example.org"))
            val reply = feedMessage("reply").copy(conversation = conversationOf(emptyList()))
            val asked = reply.copy(id = "asked", sender = MailSender("Grace", "grace@example.org"))
            val feed = searching("a")
            runCurrent()
            source.cachedReads.last().complete(InboxSnapshot(listOf(reply)))
            feed.show(MailScope.AllMail, fromGrace)
            typingPauses()
            source.searches.last().complete(InboxSnapshot(listOf(asked)))
            runCurrent()
            val shown = SearchableMail(feed.messages).matching(fromGrace, found = feed.found)
            assertEquals(listOf("asked"), shown.map { it.id })

            feed.refresh()
            typingPauses()
            source.searches.last().complete(InboxSnapshot(listOf(asked)))
            runCurrent()
            source.cachedReads.last().complete(InboxSnapshot(listOf(reply)))
            runCurrent()
            assertEquals(listOf("asked"), feed.ids)
        }

    @Test
    fun aFilterReplacesTheRowsOfTheOldOne() =
        searchTest {
            val feed = searching("a")
            typingPauses()
            source.searches.last().complete(snapshot("old"))
            runCurrent()
            feed.query = MailQuery(filters = InboxFilters(status = ReadStatus.Unread))
            runCurrent()
            source.cachedReads.last().complete(snapshot("unread"))
            runCurrent()
            assertEquals(listOf("unread"), feed.ids)
        }

    @Test
    fun refreshingASearchKeepsWhatTheServerFoundWhileItAsksAgain() =
        searchTest {
            val feed = searching("a")
            typingPauses()
            source.searches.last().complete(snapshot("old"))
            runCurrent()
            feed.refresh()
            runCurrent()
            source.cachedReads.last().complete(snapshot("kept"))
            runCurrent()
            assertEquals(listOf("kept", "old"), feed.ids)
            typingPauses()
            assertEquals(2, source.searches.size)
        }

    @Test
    fun anUnreachableServerIsNamedOverTheDevicesMail() =
        searchTest {
            val feed = searching("a")
            typingPauses()
            source.searches.last().complete(
                InboxSnapshot(emptyList(), listOf(UnavailableAccount("Ada", MailFailure.Unreachable))),
            )
            runCurrent()
            assertEquals(listOf("a"), feed.ids)
            assertNotNull(feed.notice)
        }
}
