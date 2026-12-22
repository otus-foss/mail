package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.dates.presentation.putAwayTickets
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeListDates
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the top of the Inbox and Upcoming make of one conversation of two mails. */
class ConversationDateListsTest {
    private val server = FakeMailServer(TICKET_FOLDERS, conversationMail("older", 1))
    private val plain = server.source(adaLogins(), InMemoryMailCache())

    init {
        server.add(conversationMail("newer", 2))
    }

    private fun conversationMail(
        id: String,
        hour: Int,
    ) = emailAt(id, hour).replace("t-$id", "t-trip")

    private fun dates(
        older: DateRecord,
        newer: DateRecord,
    ) = FakeListDates {
        add(
            ADA_LOGIN.id,
            mapOf("older" to older.copy(arrived = 1), "newer" to newer.copy(arrived = 2)),
        )
    }

    private suspend fun top(
        dates: ListDates,
        day: LocalDate = TICKET_DAY,
    ) = ticketsOnTop(plain, dates) { day }.messages(MailScope.Inbox, MailQuery()).messages

    private suspend fun upcomingDay(
        dates: ListDates,
        day: LocalDate = TICKET_DAY,
    ) = UpcomingSource(plain, dates, { FOLDERS_BY_ID }, { day }) { TimeZone.UTC }
        .messages(MailScope.Upcoming, MailQuery())
        .messages
        .map {
            it.placedBy
                ?.at
                ?.date
                ?.day
        }

    @Test
    fun aTicketForTodayNamesTheConversationBeforeALaterBillAlsoOncePutAway() =
        runTest {
            val bill = MailDate(DateKind.Due, LocalDate(2027, 3, 30), source = DateSource.Booking)
            val dates = dates(record(0, leg(10, booking = null)), record(0, bill))

            val row = top(dates).single { it.placedBy?.dated == true }
            assertEquals(listOf<Int?>(10), upcomingDay(dates))

            dates.kept.putAwayTickets(row, TICKET_DAY)

            assertEquals(emptyList(), top(dates).filter { it.placedBy?.dated == true })
            assertEquals(listOf<Int?>(10), upcomingDay(dates), "It keeps its date")
        }

    @Test
    fun aDateTheUserMovedEarlierStaysOffBothOnItsOldDay() =
        runTest {
            val booked = leg(12, booking = "K1|1")
            val dates = dates(record(0, booked, leg(20, booking = "K1|2")), record(0, booked))
            dates.load()
            val moved = booked.movedTo(LocalDate(2027, 3, 10), booked.time, TimeZone.UTC)
            dates.kept.change(MessageKey(ADA_LOGIN.id, "newer"), booked, moved)
            val after = TICKET_DAY.plus(DatePeriod(days = 1))

            assertEquals(emptyList(), top(dates, after).filter { it.placedBy?.dated == true })
            assertEquals(listOf<Int?>(20), upcomingDay(dates, after))
        }
}
