package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.Withdrawal
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.dates.presentation.putAwayTickets
import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.listedAt
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.SearchableMail
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeListDates
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which conversations stand on top of the Inbox for their ticket, and in which order. */
class DatedMailSourceTest {
    private val server =
        FakeMailServer(TICKET_FOLDERS, listOf(emailAt("m1", 9), emailAt("m2", 8), emailAt("bill", 3)).joinToString())
    private val plain = server.source(adaLogins(), InMemoryMailCache())

    private fun inbox(vararg records: Pair<String, DateRecord>) =
        ticketsOnTop(plain, FakeListDates { add(ADA_LOGIN.id, records.toMap()) })

    private suspend fun DatedMailSource.ids() = messages(MailScope.Inbox, MailQuery()).emailIds()

    @Test
    fun ticketsOfTodayAndTomorrowStandOnTopSoonestFirst() =
        runTest {
            server.add(emailAt("old", 1, "r"))
            server.add(emailAt("filed", 2, "z"))
            server.add(emailAt("later", 4, "z"))
            val source =
                inbox(
                    "m2" to ticket(11, hour = 7),
                    "old" to ticket(10, hour = null),
                    "filed" to ticket(10, hour = 18),
                    "later" to ticket(12),
                    "bill" to record(0, MailDate(DateKind.Due, TICKET_DAY, source = DateSource.Booking)),
                )

            val rows = source.messages(MailScope.Inbox, MailQuery()).messages

            assertEquals(listOf("old", "filed", "m2", "m1", "bill"), rows.map { it.emailId })
            assertEquals(listOf("01:00", "02:00", "08:00"), rows.take(3).map { it.listedAt.time }, "As they arrived")
            assertEquals(
                listOf("old", "filed", "m2", "m1", "bill"),
                source.cached(MailScope.Inbox, MailQuery()).emailIds(),
            )
            val oldestFirst =
                InboxFilters(sort = FilterSort.OldestFirst)
            assertEquals(
                listOf("old", "filed", "m2"),
                SearchableMail(rows).matching(InboxSearch(), oldestFirst).take(3).map { it.emailId },
            )
        }

    @Test
    fun aTicketPutAwayStaysAwayWhenTheConversationRepeatsIt() =
        runTest {
            server.add(emailAt("again", 10).replace("t-again", "t-bill"))
            val dates = FakeListDates { add(ADA_LOGIN.id, mapOf("bill" to ticket(10), "again" to ticket(10))) }
            val source = ticketsOnTop(plain, dates)
            assertEquals(listOf("again", "m1", "m2"), source.ids())

            dates.load()
            val top = source.messages(MailScope.Inbox, MailQuery()).messages.first()
            dates.kept.putAwayTickets(top, TICKET_DAY)
            server.add(emailAt("third", 11).replace("t-third", "t-bill"))
            dates.kept.add(ADA_LOGIN.id, mapOf("third" to ticket(10)))

            assertEquals(listOf("third", "m1", "m2"), source.ids())
            assertEquals(
                null,
                source
                    .messages(MailScope.Inbox, MailQuery())
                    .messages
                    .first()
                    .placedBy,
            )
        }

    @Test
    fun theReturnLegComesUpAfterTheTicketAndItsReminderWerePutAway() =
        runTest {
            server.add(emailAt("again", 10).replace("t-again", "t-bill"))
            val trip = record(0, leg(10, booking = null), leg(15, booking = null))
            val reminder = record(0, MailDate(DateKind.Event, TICKET_DAY, source = DateSource.Words("10 March", 0, 8)))
            var today = TICKET_DAY
            val dates = FakeListDates { add(ADA_LOGIN.id, mapOf("bill" to trip, "again" to reminder)) }
            val source = ticketsOnTop(plain, dates) { today }
            val top = source.messages(MailScope.Inbox, MailQuery()).messages.first()

            dates.kept.putAwayTickets(top, TICKET_DAY)
            today = LocalDate(2027, 3, 14)

            val row = source.messages(MailScope.Inbox, MailQuery()).messages.first()
            assertEquals("again", row.emailId)
            assertEquals(
                LocalDate(2027, 3, 15),
                row.placedBy
                    ?.at
                    ?.date,
            )
        }

    @Test
    fun aSearchOrAFilterShowsTheRowsAsTheyArrived() =
        runTest {
            val source = inbox("bill" to ticket(10))
            val rows = source.messages(MailScope.Inbox, MailQuery()).messages
            assertEquals(listOf("bill", "m1", "m2"), rows.map { it.emailId })

            val searched = SearchableMail(rows).matching(InboxSearch(query = "Hi"))
            val filtered = SearchableMail(rows).matching(InboxSearch(), InboxFilters(status = ReadStatus.Unread))

            assertEquals(listOf("m1", "m2", "bill"), searched.map { it.emailId })
            assertEquals(listOf("m1", "m2", "bill"), filtered.map { it.emailId })
        }

    @Test
    fun onlyTheInboxItselfHasThem() =
        runTest {
            server.add(emailAt("old", 1, "r"))
            val source = inbox("old" to ticket(10), "bill" to ticket(10))

            val folder = source.messages(MailScope.Folder(ADA_LOGIN.id, "a"), MailQuery())
            val unread = source.messages(MailScope.Inbox, MailQuery(InboxFilters(status = ReadStatus.Unread)))

            assertEquals(listOf("m1", "m2", "bill"), folder.emailIds())
            assertEquals(listOf("m1", "m2", "bill"), unread.emailIds())
        }

    @Test
    fun mailInTrashSpamOrSentAloneGetsNoPlace() =
        runTest {
            server.add(emailAt("binned", 1, "t"))
            server.add(emailAt("spam", 2, "j"))
            server.add(emailAt("sent", 4, "s"))

            val source = inbox("binned" to ticket(10), "spam" to ticket(10), "sent" to ticket(10))

            assertEquals(listOf("m1", "m2", "bill"), source.ids())
        }

    @Test
    fun aConversationShowsOnceAsItsNewestDatedMailSays() =
        runTest {
            server.add(emailAt("c1", 1, "z"))
            server.add(emailAt("c2", 2, "r").replace("t-c2", "t-c1"))
            server.add(emailAt("m3", 10).replace("t-m3", "t-m2"))

            val source = inbox("c1" to ticket(10), "c2" to ticket(11), "m2" to ticket(10))

            // c1 is the Archive's row of its conversation, at the time the newer mail's ticket names.
            assertEquals(listOf("m3", "c1", "m1", "bill"), source.ids())
        }

    @Test
    fun aDateThatIsNotTodayOrTomorrowForTheConversationMovesNothing() =
        runTest {
            server.add(emailAt("m3", 10).replace("t-m3", "t-bill"))

            val source = inbox("bill" to ticket(10), "m3" to ticket(20))

            assertEquals(listOf("m3", "m1", "m2"), source.ids(), "The newer mail moved the ticket on")
        }

    @Test
    fun aVisitThatANewerMailOfTheConversationCallsOffStaysDown() =
        runTest {
            server.add(emailAt("visit", 1, "z"))
            server.add(emailAt("off", 2, "z").replace("t-off", "t-visit"))
            val off = record(0).copy(found = FoundDates(withdrawals = listOf(Withdrawal(DateKind.Event))))

            val source = inbox("visit" to ticket(10), "off" to off)

            assertEquals(listOf("m1", "m2", "bill"), source.ids())
        }

    @Test
    fun eachLoginHasItsOwnTickets() =
        runTest {
            val work = JmapLogin("work", ADA_LOGIN.sessionUrl, ADA_LOGIN.username, "Work")
            val both = server.source(adaLogins(work), InMemoryMailCache())
            val source = ticketsOnTop(both, FakeListDates { add("work", mapOf("bill" to ticket(10))) })

            val top = source.messages(MailScope.Inbox, MailQuery()).messages.first()

            assertEquals("work" to "bill", top.location.accountId to top.emailId)
        }

    @Test
    fun withTheSwitchOffNothingComesUp() =
        runTest {
            val off = MailDates(store = null) { false }
            val source = ticketsOnTop(plain, FakeListDates(off) { add(ADA_LOGIN.id, mapOf("bill" to ticket(10))) })

            assertEquals(listOf("m1", "m2", "bill"), source.ids())
        }
}
