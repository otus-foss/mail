package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.messages.domain.DateFilter
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.SizeFilter
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A filter over several folders is one list on the server, and starts with the rows already shown. */
class CombinedListingTest {
    private val server =
        FakeMailServer(
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "b", "name": "Trash", "role": "trash"},
                {"id": "r", "name": "Receipts"}, {"id": "w", "name": "Work"}""",
            listOf(
                emailAt("m1", 10),
                emailAt("m2", 9, "r"),
                emailAt("m3", 8, "w"),
                emailAt("m4", 7),
                emailAt("m5", 6, "b"),
            ).joinToString(),
        )
    private val source = server.source(adaLogins(), limit = 2)
    private val unread = MailQuery(InboxFilters(status = ReadStatus.Unread))

    private val InboxSnapshot.ids get() = messages.map { it.emailId }

    @Test
    fun aFilterAsksOnceForAllFoldersAndPagesThroughThemTogether() =
        runTest {
            val first = source.messages(MailScope.AllMail, unread)
            assertEquals(1, server.calls("Email/query").size)
            assertEquals(listOf("m1", "m2"), first.ids)
            assertEquals(listOf("Inbox", "Receipts"), first.messages.map { it.location.mailbox })
            assertTrue(first.hasMore)
            val all = source.more(MailScope.AllMail, unread)
            assertEquals(listOf("m1", "m2", "m3", "m4"), all.ids)
            assertFalse(all.hasMore)
            assertEquals(all.ids, source.cached(MailScope.AllMail, unread).ids, "Kept for the next visit")
        }

    @Test
    fun aChoiceOnlyTheDeviceChecksIsOneListToo() =
        runTest {
            source.messages(MailScope.AllMail, MailQuery(InboxFilters(types = setOf(TypeFacet.CalendarInvites))))
            assertEquals(1, server.calls("Email/query").size)
        }

    @Test
    fun withoutAFilterEachFolderKeepsTheListItsPageShares() =
        runTest {
            source.messages(MailScope.AllMail)
            assertEquals(3, server.calls("Email/query").size)
        }

    @Test
    fun beforeTheServerAnswersAFilterShowsMatchesFromEveryFoldersOwnList() =
        runTest {
            source.messages(MailScope.AllMail)
            assertEquals(listOf("m1", "m2", "m3", "m4"), source.cached(MailScope.AllMail, unread).ids)
        }

    @Test
    fun aKnownAccountGetsItsListInTheSameRequestAsItsChanges() =
        runTest {
            source.messages(MailScope.Inbox)
            val requests = server.bodies.size
            server.add(emailAt("new", 11))
            assertEquals("new", source.messages(MailScope.Inbox).ids.first())
            assertEquals(2, server.bodies.size - requests, "The changes with the list, then the new mail")
        }

    @Test
    fun aRefusedListLoadsAgainWithoutItsChanges() =
        runTest {
            server.followsQueries = true
            source.messages(MailScope.Inbox)
            server.refused = setOf("Email/queryChanges")
            val requests = server.bodies.size
            assertEquals(listOf("m1", "m4"), source.messages(MailScope.Inbox).ids)
            assertEquals(2, server.bodies.size - requests)
        }

    @Test
    fun shownRowsNarrowWithoutARequest() =
        runTest {
            val shown = source.messages(MailScope.AllMail).messages
            val requests = server.bodies.size
            val read = MailQuery(InboxFilters(status = ReadStatus.Read))
            assertEquals(shown, source.narrowed(shown, unread))
            assertEquals(emptyList(), source.narrowed(shown, read))
            assertEquals(emptyList(), source.narrowed(shown, MailQuery(InboxFilters(date = DateFilter.Today))))
            assertEquals(requests, server.bodies.size)
        }

    @Test
    fun choicesARowCannotTellAreNotNarrowed() =
        runTest {
            val shown = source.messages(MailScope.AllMail).messages
            val untold =
                listOf(
                    InboxFilters(size = SizeFilter.Over1Mb),
                    InboxFilters(types = setOf(TypeFacet.Newsletters)),
                    InboxFilters(quick = setOf(QuickFacet.AwaitingReply)),
                )
            untold.forEach { assertNull(source.narrowed(shown, MailQuery(it)), "$it") }
        }
}
