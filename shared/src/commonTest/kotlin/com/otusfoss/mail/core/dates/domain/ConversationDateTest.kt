package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ConversationDateTest {
    private val folders =
        MailboxRole.entries.associate { it.wire to MessageFolder(it.wire, listOf(it.title), it) }

    private fun words(
        day: Int,
        kind: DateKind = DateKind.Due,
    ) = MailDate(kind, LocalDate(2027, 1, day), source = DateSource.Words("by then", 0, 2))

    private fun booked(
        day: Int,
        booking: String? = "AB12|1",
    ) = MailDate(DateKind.Event, LocalDate(2027, 1, day), booking = booking, source = DateSource.Booking)

    /** One mail of a conversation: the mailbox it is in and its dates. */
    private class Mail(
        val dates: List<MailDate>,
        val box: String = "inbox",
        val removed: Set<DateKind> = emptySet(),
        val named: List<MailDate> = dates,
    )

    private fun mail(vararg dates: MailDate) = Mail(dates.toList())

    /** The named date of [newestFirst] on [today] in January: the mail's index and the date's day. */
    private fun named(
        vararg newestFirst: Mail,
        today: Int = 24,
    ): Pair<Int, Int>? {
        val byKey = newestFirst.withIndex().associate { MessageKey("ada", "${it.index}") to it.value }
        val found =
            conversationDate(
                byKey.map { it.key to setOf(it.value.box) },
                folders,
                LocalDate(2027, 1, today),
                speaksFor = { byKey.getValue(it).run { MailStatement(named, removed) } },
            ) { byKey.getValue(it).dates }
        return found?.let { it.mail.emailId.toInt() to it.date.day.day }
    }

    @Test
    fun theNewestMailWithADateComingNamesIt() {
        assertEquals(1 to 30, named(mail(), mail(words(30)), mail(words(27))))
        assertNull(named(mail(), mail()))
        assertNull(named())
    }

    @Test
    fun aNewerMailsWordsSpeakForTheOlderDatesOfTheirKindAlsoWhenOver() {
        assertNull(named(mail(words(20)), mail(words(28))))
        assertNull(named(mail(words(20, DateKind.Event)), mail(booked(28))))
        assertEquals(1 to 28, named(mail(words(20)), mail(words(28, DateKind.Event))))
    }

    @Test
    fun aMovedVisitShowsItsNewDayAndNotTheOldOne() {
        val confirmed = mail(*datesOf("Your appointment is on 28 January 2027.").toTypedArray())
        val moved = mail(*datesOf("Your appointment has been rescheduled to 29 January 2027.").toTypedArray())
        val broughtForward = mail(*datesOf("Your appointment has been rescheduled to 26 January 2027.").toTypedArray())

        assertEquals(0 to 29, named(moved, confirmed))
        assertEquals(0 to 26, named(broughtForward, confirmed))
    }

    private fun datesOf(body: String): List<MailDate> =
        findWrittenDates(DateMail("Your appointment", listOf(body), LocalDate.parse(TUESDAY)))

    @Test
    fun aNewerBookingSpeaksForOlderDatesWithoutABookingOnly() {
        assertNull(named(mail(booked(20)), mail(words(28, DateKind.Event))))
        assertNull(named(mail(booked(20)), mail(booked(28, booking = null))))
        assertEquals(1 to 28, named(mail(booked(20)), mail(words(28))))
    }

    @Test
    fun aBoardingPassLeavesTheReturnFlightOfTheOlderConfirmation() {
        val boardingPass = mail(booked(23, "AB12|1"))
        val confirmation = mail(booked(23, "AB12|1"), booked(30, "AB12|2"))

        assertEquals(1 to 30, named(boardingPass, confirmation))
    }

    @Test
    fun bookingDataWithoutANumberSpeaksForOlderDatesOfItsKindWithoutOne() {
        val again = mail(booked(20, booking = null))

        assertNull(named(again, mail(words(28, DateKind.Event))))
        assertNull(named(again, mail(booked(28, booking = null))))
        assertEquals(1 to 28, named(again, mail(words(28))))
        assertEquals(1 to 28, named(again, mail(booked(28))))
    }

    @Test
    fun aCheckInReminderLeavesTheReturnFlight() {
        val reminder = mail(words(25, DateKind.Event))
        val confirmation = mail(booked(25, "AB12|1"), booked(30, "AB12|2"))

        assertEquals(0 to 25, named(reminder, confirmation))
        assertEquals(1 to 30, named(reminder, confirmation, today = 26))
    }

    @Test
    fun aMailWithoutTheRepeatedDayIsStillSpokenFor() {
        val reminder = mail(words(25, DateKind.Event))
        val confirmation = mail(booked(25, "AB12|1"), booked(30, "AB12|2"))
        val unrelated = mail(words(29, DateKind.Event))

        assertEquals(1 to 30, named(reminder, confirmation, unrelated, today = 26))
        assertNull(named(reminder, unrelated, today = 26))
    }

    @Test
    fun aNewDaySpeaksForTheInvoiceAndItsReminder() {
        val invoice = mail(words(28))
        val newDay = mail(words(30))

        assertEquals(0 to 30, named(newDay, mail(words(28)), invoice))
        assertNull(named(newDay, mail(words(28)), invoice, today = 31))
    }

    @Test
    fun aDateThatMayNotShowStillCountsAsNamed() {
        val reminder = Mail(emptyList(), named = listOf(words(25, DateKind.Event)))
        val confirmation = Mail(listOf(booked(30, "AB12|2")), named = listOf(booked(25), booked(30, "AB12|2")))

        assertEquals(1 to 30, named(reminder, confirmation, today = 26))
    }

    @Test
    fun aDayTheUserChangedInTheNewerMailIsTheOnlyOneLeftOfTheRepeatedDate() {
        val later = mail(words(25).movedTo(LocalDate(2027, 1, 27), null, TimeZone.UTC))
        val sooner = mail(words(29).movedTo(LocalDate(2027, 1, 25), null, TimeZone.UTC))

        assertEquals(0 to 27, named(later, mail(words(25))))
        assertNull(named(later, mail(words(25)), today = 28))
        assertNull(named(sooner, mail(words(29)), today = 26))
    }

    @Test
    fun aDayTheUserChangedInTheOlderMailOutlivesAReminderButNotANewDay() {
        val moved = mail(words(25).movedTo(LocalDate(2027, 1, 29), null, TimeZone.UTC))
        val reminder = mail(words(25))

        assertEquals(0 to 25, named(reminder, moved))
        assertEquals(1 to 29, named(reminder, moved, today = 26))
        assertNull(named(mail(words(27)), moved, today = 28))
    }

    @Test
    fun aMailWhoseDatesWereRemovedSpeaksForTheirKinds() {
        val removed = Mail(emptyList(), removed = setOf(DateKind.Due))

        assertNull(named(removed, mail(words(29)), mail(words(29))))
        assertEquals(2 to 29, named(removed, mail(words(27)), mail(words(29, DateKind.Event))))
    }

    @Test
    fun aMailInTrashOrSpamSpeaksForNothing() {
        listOf("trash", "junk", "sent", "drafts", "scheduled").forEach { box ->
            val quiet = Mail(listOf(words(30)), box)

            assertEquals(1 to 28, named(quiet, mail(words(28))), box)
        }
    }

    @Test
    fun anEventTodayOrTomorrowInAnOlderMailComesBeforeALaterDeadline() {
        val bill = mail(words(30))

        assertEquals(1 to 24, named(bill, mail(booked(24))))
        assertEquals(1 to 25, named(bill, mail(booked(25))))
        assertEquals(0 to 30, named(bill, mail(booked(26))))
        assertEquals(2 to 24, named(bill, mail(booked(25)), mail(booked(24, "CD34|1"))), "The soonest one")
    }

    @Test
    fun aTicketForTodayComesBeforeAnotherTicketOfANewerMail() {
        val outbound = mail(booked(24, "AB12|1"))
        val back = mail(booked(30, "CD34|1"))
        val bill = mail(words(31))

        assertEquals(1 to 24, named(back, outbound))
        assertEquals(2 to 24, named(bill, back, outbound))
        assertEquals(0 to 30, named(back, outbound, today = 25), "Once its day is over")
        assertEquals(0 to 24, named(mail(booked(24, "CD34|1")), outbound), "The newest mail's on one day")
    }

    @Test
    fun aDeadlineOnAnEarlierDayOrTheSameDayKeepsItsPlace() {
        assertEquals(0 to 24, named(mail(words(24)), mail(booked(25))))
        assertEquals(0 to 24, named(mail(words(24)), mail(booked(24))))
        assertEquals(0 to 25, named(mail(words(25)), mail(booked(25))))
    }

    @Test
    fun anOlderEventThatIsSpokenForOrDoesNotCountLeavesTheDeadline() {
        val bill = mail(words(30))
        val ticket = mail(booked(24, booking = null))
        val moved = mail(words(28, DateKind.Event))
        val off = Mail(emptyList(), removed = setOf(DateKind.Event))

        assertEquals(0 to 30, named(bill, moved, ticket))
        assertEquals(1 to 30, named(off, bill, ticket))
        assertEquals(0 to 30, named(bill, Mail(listOf(booked(24)), box = "trash")))
    }

    @Test
    fun withinOneMailTheSoonestDateComingStillCounts() {
        assertEquals(0 to 26, named(mail(words(20), words(26), words(30))))
    }
}
