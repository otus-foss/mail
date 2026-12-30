package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.domain.SearchableMail
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeListDates
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Which conversations stand on top of the Inbox for a reply to the user, and for how long. */
class RepliedMailSourceTest {
    private val server = FakeMailServer(TICKET_FOLDERS)
    private var now = Instant.parse("2026-10-18T20:00:00Z")

    private fun replies(source: MailSource = server.source(adaLogins(), InMemoryMailCache())) =
        RepliedMailSource(
            source,
            own = { OwnAddresses(mapOf(ADA_LOGIN.id to listOf(ADA, ADA_ALIAS))) },
            now = { now },
            zone = { TimeZone.UTC },
        ) { MailScope.Inbox }

    private suspend fun MailSource.rows() = messages(MailScope.Inbox, MailQuery()).messages

    private fun List<MailMessage>.ids() = map { it.emailId }

    private fun List<MailMessage>.repliers() =
        mapNotNull {
            it.placedBy
                ?.reply
                ?.sender
                ?.name
        }

    /** An email of thread [thread], received at [hour] on 18 October. */
    private fun mail(
        id: String,
        thread: String,
        hour: Int,
        box: String = "a",
        from: String = MARTIN,
        keywords: String = "",
        extra: String = "",
    ) = """{"id": "$id", "threadId": "$thread", "subject": "Hi", "mailboxIds": {"$box": true},
        "from": [{"name": "${from.substringBefore('@')}", "email": "$from"}], "keywords": {$keywords}, $extra
        "receivedAt": "2026-10-18T${hour.toString().padStart(2, '0')}:00:00Z"}"""

    /** The user's own mail of thread [thread], in Sent. */
    private fun sent(
        id: String,
        thread: String,
        hour: Int,
    ) = mail(id, thread, hour, box = "s", from = ADA, keywords = SEEN)

    private fun add(vararg emails: String) = emails.forEach(server::add)

    @Test
    fun newRepliesStandOnTopNewestReplyFirst() =
        runTest {
            add(sent("a0", "a", 1), mail("a1", "a", 2), sent("b0", "b", 3), mail("b1", "b", 5))
            add(mail("other", "c", 9))
            val source = replies()

            val rows = source.rows()

            assertEquals(listOf("b1", "a1", "other"), rows.ids())
            assertEquals(listOf("martin", "martin"), rows.repliers())
            assertEquals(listOf("b1", "a1", "other"), source.cached(MailScope.Inbox, MailQuery()).emailIds())
        }

    @Test
    fun aReplyTheUserReadOrAnsweredKeepsItsPlace() =
        runTest {
            add(sent("a0", "a", 1), mail("read", "a", 2, keywords = SEEN))
            add(sent("b0", "b", 1), mail("flagged", "b", 3, keywords = ANSWERED))
            add(sent("c0", "c", 1), mail("answered", "c", 4), sent("c2", "c", 5))
            add(mail("other", "d", 9))

            val rows = replies().rows()

            assertEquals(listOf("other", "answered", "flagged", "read"), rows.ids())
            assertEquals(emptyList(), rows.repliers())
        }

    @Test
    fun onlyAPersonsReplyToTheUsersOwnMailCounts() =
        runTest {
            add(sent("a0", "a", 1), mail("away", "a", 2, extra = AUTO_REPLY))
            add(sent("b0", "b", 1), mail("bounce", "b", 3, extra = REPORT))
            add(sent("c0", "c", 1), mail("list", "c", 4, extra = LIST))
            add(mail("stranger", "d", 5))
            add(sent("e0", "e", 1), mail("own", "e", 6, from = ADA_ALIAS))
            add(sent("f0", "f", 1))
            add(mail("other", "g", 9))

            val rows = replies().rows()

            assertEquals(listOf("other", "own", "stranger", "list", "bounce", "away"), rows.ids())
            assertEquals(emptyList(), rows.repliers())
        }

    @Test
    fun anOutOfOfficeNoteAfterAReplyLeavesTheReplyOnTop() =
        runTest {
            add(sent("a0", "a", 1), mail("reply", "a", 2), mail("away", "a", 3, extra = AUTO_REPLY))
            add(mail("other", "b", 9))

            val rows = replies().rows()

            assertEquals(listOf("away", "other"), rows.ids())
            assertEquals(listOf("martin"), rows.repliers())
        }

    @Test
    fun aReplyLeavesTheTopThreeDaysAfterItCame() =
        runTest {
            add(sent("a0", "a", 1), mail("a1", "a", 2), mail("other", "b", 9))
            val source = replies()
            val arrived = Instant.parse("2026-10-18T02:00:00Z")

            now = arrived + 3.days - 1.hours
            assertEquals(listOf("a1", "other"), source.rows().ids())

            now = arrived + 3.days
            assertEquals(listOf("other", "a1"), source.rows().ids())
        }

    @Test
    fun aReplyBeyondTheLoadedPagesStillComesUp() =
        runTest {
            add(sent("a0", "a", 1), mail("a1", "a", 2), mail("other", "b", 9))

            val pages = FirstRowPage(server.source(adaLogins(), InMemoryMailCache()))

            val rows = replies(pages).rows()

            assertEquals(listOf("a1", "other"), rows.ids())
            assertEquals(listOf("martin"), rows.repliers())
            assertEquals(
                ReadStatus.Unread,
                pages.narrowedTo
                    .single()
                    .filters.status,
            )
        }

    @Test
    fun aReadRowLeavesTheTopAtOnceAndAFilteredListHasNoneOnTop() =
        runTest {
            add(sent("a0", "a", 1), mail("a1", "a", 2), mail("other", "b", 9))
            val source = replies()
            val rows = source.rows()

            val read = rows.map { it.copy(attributes = it.attributes.copy(unread = false)) }
            assertEquals(listOf("other", "a1"), SearchableMail(read).matching(InboxSearch()).ids())
            val unread = InboxFilters(status = ReadStatus.Unread)
            assertEquals(listOf("other", "a1"), SearchableMail(rows).matching(InboxSearch(), unread).ids())
            assertEquals(emptyList(), source.messages(MailScope.Inbox, MailQuery(unread)).messages.repliers())
        }

    @Test
    fun aTicketOfTodayStaysAboveAReply() =
        runTest {
            add(sent("a0", "a", 1), mail("a1", "a", 2), mail("show", "b", 1), mail("other", "c", 9))
            val dates = FakeListDates { add(ADA_LOGIN.id, mapOf("show" to ticket(10))) }
            val source = replies(ticketsOnTop(server.source(adaLogins(), InMemoryMailCache()), dates))

            val rows = source.rows()

            assertEquals(listOf("show", "a1", "other"), rows.ids())
            assertEquals(listOf("martin"), rows.repliers())
        }

    /** [source] as if its first page of the whole list held the newest row alone. */
    private class FirstRowPage(
        private val source: MailSource,
    ) : MailSource by source {
        val narrowedTo = mutableListOf<MailQuery>()

        override suspend fun messages(
            scope: MailScope,
            query: MailQuery,
        ): InboxSnapshot {
            val all = source.messages(scope, query)
            if (query == MailQuery()) return all.copy(messages = all.messages.take(1), hasMore = true)
            narrowedTo += query
            return all
        }
    }

    private companion object {
        const val ADA = "ada@example.org"
        const val ADA_ALIAS = "countess@example.org"
        const val MARTIN = "martin@example.org"
        const val SEEN = """"${'$'}seen": true"""
        const val ANSWERED = """"${'$'}answered": true"""
        const val AUTO_REPLY = """"header:Auto-Submitted:asText": "auto-replied","""
        const val REPORT = """"header:Content-Type:asRaw": "multipart/report; report-type=delivery-status","""
        const val LIST = """"header:List-Id:asText": "<news.example.org>","""
    }
}
