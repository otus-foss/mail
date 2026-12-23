package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.dates.domain.off
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which date whole conversations name, from the records and decisions of their mails. */
class ConversationDatesTest {
    @Test
    fun aBookingCalledOffByNumberStillSpeaksForTheOlderWords() {
        listOf(14, 12).forEach { inWords ->
            val conversation =
                Conversation(
                    "words" to record(0, said(inWords)),
                    "ticket" to record(0, leg(12)),
                    "off" to record(0, calls = listOf(off(12))),
                )

            assertNull(conversation.on(1), "Words of day $inWords came back")
        }
    }

    private fun seats(
        day: Int,
        part: Int,
        hour: Int = 7,
    ) = leg(day, hour, booking = "AB12|$part")

    @Test
    fun aReminderOfTheOldTimeLeavesTheReturnFlight() {
        val conversation =
            Conversation(
                "booked" to record(0, seats(12, part = 1), seats(15, part = 2)),
                "later" to record(0, seats(12, part = 1, hour = 8)),
                "reminder" to record(0, said(12)),
            )

        assertEquals("reminder" to 12, conversation.on(1))
        assertEquals("booked" to 15, conversation.on(13))
    }

    @Test
    fun aReminderOfTheNewDayRepeatsTheBookingAsAWhole() {
        val conversation =
            Conversation(
                "booked" to record(0, seats(12, part = 1), seats(15, part = 2)),
                "moved" to record(0, seats(13, part = 1)),
                "reminder" to record(0, said(13)),
            )

        assertEquals("reminder" to 13, conversation.on(1))
        assertEquals("booked" to 15, conversation.on(14))
    }

    @Test
    fun theReturnFlightStaysInEveryOrderOfArrival() {
        listOf(12, 13).forEach { moved ->
            listOf(
                "booked" to record(0, seats(12, part = 1), seats(15, part = 2)),
                "moved" to record(0, seats(moved, part = 1, hour = 8)),
                "reminder" to record(0, said(moved)),
            ).orders().forEach { order ->
                val shown = Conversation(*order.toTypedArray()).on(14)

                assertEquals(15, shown?.second, "Moved to $moved, arrived ${order.map { it.first }}")
            }
        }
    }

    @Test
    fun partsOfOneNumberInTwoMailsAreOneBooking() {
        val conversation =
            Conversation(
                "outward" to record(0, seats(12, part = 1)),
                "back" to record(0, seats(15, part = 2)),
                "reminder" to record(0, said(12)),
            )

        assertEquals("reminder" to 12, conversation.on(1))
        assertEquals("back" to 15, conversation.on(13))
    }

    @Test
    fun twoBookingsOfOneThreadNeverTakeEachOther() {
        listOf("outward" to record(0, leg(12, booking = "K1")), "stay" to record(0, leg(20, booking = "H7")))
            .orders()
            .forEach { order ->
                val conversation = Conversation(*order.toTypedArray())

                assertEquals(order.last().first, conversation.on(1)?.first, "The newest with a day coming")
                assertEquals("stay" to 20, conversation.on(13))
                assertNull(conversation.on(21))
            }
    }

    @Test
    fun ofABookingInWordsAndOneByNumberTheNewerOneHolds() {
        val words = "words" to record(0, said(14))
        val ticket = "ticket" to record(0, leg(12))

        assertEquals("words" to 14, Conversation(ticket, words).on(1))
        assertEquals("ticket" to 12, Conversation(words, ticket).on(1))
        assertNull(Conversation(words, ticket).on(13))
    }

    @Test
    fun theSameDayInWordsAndByNumberShowsOnceFromTheNewerMail() {
        listOf("words" to record(0, said(12)), "ticket" to record(0, leg(12))).orders().forEach { order ->
            val conversation = Conversation(*order.toTypedArray())

            assertEquals(order.last().first to 12, conversation.on(1))
            assertNull(conversation.on(13))
        }
    }

    @Test
    fun aDateTheUserChangedStaysWhenItsDayIsRepeatedAfterwards() {
        val conversation = Conversation("first" to record(0, said(12)))
        conversation.dates.change(
            MessageKey("ada", "first"),
            said(12),
            said(12).movedTo(LocalDate(2027, 3, 16), null, TimeZone.UTC),
        )

        conversation.arrives("again", record(0, said(12)))

        assertEquals("again" to 12, conversation.on(1))
        assertEquals("first" to 16, conversation.on(13))
    }

    @Test
    fun aBookedDateTheUserMovedEarlierDoesNotComeBackFromTheConfirmation() {
        val conversation =
            Conversation(
                "confirmation" to record(0, seats(12, part = 1), seats(20, part = 2)),
                "pass" to record(0, seats(12, part = 1)),
            )
        conversation.move("pass", seats(12, part = 1), to = 10)

        assertEquals("pass" to 10, conversation.on(10))
        listOf(11, 12, 13).forEach { assertEquals("confirmation" to 20, conversation.on(it), "On $it") }
    }

    @Test
    fun aMovedDateLeavesAnotherBookingOnItsOldDay() {
        val other = leg(12, hour = 18, booking = "H7|1")
        val conversation =
            Conversation(
                "confirmation" to record(0, seats(12, part = 1), other),
                "pass" to record(0, seats(12, part = 1)),
            )
        conversation.move("pass", seats(12, part = 1), to = 10)

        assertEquals("confirmation" to 12, conversation.on(11))
    }

    private fun Conversation.move(
        id: String,
        from: MailDate,
        to: Int,
    ) = dates.change(MessageKey("ada", id), from, from.movedTo(LocalDate(2027, 3, to), from.time, TimeZone.UTC))

    @Test
    fun aRemovedDateStaysAwayAfterANewReadingFindsNothing() {
        val conversation = Conversation("first" to record(0, said(12)), "new" to record(0, said(18)))
        conversation.dates.remove(MessageKey("ada", "new"))

        conversation.dates.add("ada", mapOf("new" to record(2)))

        assertNull(conversation.on(1))
    }

    @Test
    fun anUndoneRemovalSpeaksForNothing() {
        val conversation = Conversation("first" to record(0, said(12)), "new" to record(0, said(18)))
        val undo = conversation.dates.remove(MessageKey("ada", "new"))

        undo()
        assertEquals("new" to 18, conversation.on(1))
        conversation.dates.add("ada", mapOf("new" to record(2)))

        assertEquals("first" to 12, conversation.on(1))
    }

    @Test
    fun aNewDayAfterARemovalShows() {
        val conversation = Conversation("first" to record(0, said(12)))
        conversation.dates.remove(MessageKey("ada", "first"))

        conversation.arrives("new", record(0, said(18)))

        assertEquals("new" to 18, conversation.on(1))
        assertNull(conversation.on(19))
    }

    /** On the day before the older mail's date, which then shows as long as nothing speaks for it. */
    @Test
    fun aDateTheModelFoundReplacesAnOlderOneButNotOneTheUserSet() {
        val conversation = Conversation("visit" to record(0, said(12)), "reply" to record(0, said(26)).copy(judge = 1))
        assertEquals("reply" to 26, conversation.on(11))

        conversation.move("visit", said(12), to = 15)
        assertEquals("visit" to 15, conversation.on(14))

        conversation.move("reply", said(26), to = 27)
        assertEquals("reply" to 27, conversation.on(14), "both are the user's now, and the newer one speaks")
    }

    @Test
    fun aDateTheModelFoundLeavesOneWhoseTimeTheUserSet() {
        val nine = said(12).copy(time = LocalTime(9, 0))
        val conversation = Conversation("visit" to record(0, nine), "reply" to record(0, said(26)).copy(judge = 1))

        conversation.dates.change(
            MessageKey("ada", "visit"),
            nine,
            nine.movedTo(nine.day, LocalTime(10, 0), TimeZone.UTC),
        )

        assertEquals("visit" to 12, conversation.on(11))
    }
}
