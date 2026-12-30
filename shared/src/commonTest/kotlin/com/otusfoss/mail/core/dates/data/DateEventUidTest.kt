package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DateEventUidTest {
    private val day = LocalDate(2027, 3, 12)
    private val time = LocalTime(20, 0)
    private val ticket = MailDate(DateKind.Event, day, time, title = "Nachtfalter, live", source = DateSource.Booking)
    private val date = CalendarDate(MessageKey("login", "m1"), ticket, sender = "example.org")

    private fun CalendarDate.uid(account: String = "a1") = newUid(account)

    @Test
    fun aUidIsAHashThatSaysNothingAboutTheMail() {
        val uid = date.uid()
        assertTrue(uid.length == 64 && uid.all { it in "0123456789abcdef" }, uid)
    }

    @Test
    fun aDateKeepsItsUidOnEveryDeviceAndAfterTheUserChangesIt() {
        // Another device names the login differently and knows the same account and mail.
        assertEquals(date.uid(), date.copy(mail = MessageKey("other-login", "m1")).uid())
        val moved = ticket.movedTo(LocalDate(2027, 3, 19), LocalTime(21, 0), TimeZone.UTC)
        assertEquals(date.uid(), date.copy(date = moved).uid())
        assertEquals(date.uid(), date.copy(date = moved.movedTo(day, time, TimeZone.UTC)).uid())
    }

    @Test
    fun anotherMailDateOrAccountIsAnotherEvent() {
        val others =
            listOf(
                date.copy(mail = MessageKey("login", "m2")),
                date.copy(date = ticket.copy(kind = DateKind.Due)),
                date.copy(date = ticket.copy(title = "Nachtfalter, unplugged")),
                date.copy(date = ticket.copy(day = LocalDate(2027, 3, 13))),
            ).map { it.uid() } + date.uid(account = "a2")
        assertEquals((others + date.uid()).size, (others + date.uid()).distinct().size)
    }

    @Test
    fun aBookingIsOneEventWhicheverMailNamesIt() {
        val booked = date.copy(date = ticket.copy(booking = "QX4TZ9"))
        val reminder =
            CalendarDate(
                MessageKey("login", "m9"),
                booked.date.copy(title = "Your flight tomorrow", day = LocalDate(2027, 3, 14)),
                sender = "example.org",
            )
        assertEquals(booked.uid(), reminder.uid())
        assertNotEquals(booked.uid(), booked.copy(sender = "example.ch").uid())
        assertNotEquals(booked.uid(), booked.copy(date = booked.date.copy(booking = "QX4TZ9 return")).uid())
        assertNotEquals(booked.uid(), booked.uid(account = "a2"))
    }

    @Test
    fun twoDatesOfOneBookingInOneMailAreTwoEvents() {
        val there = date.copy(date = ticket.copy(booking = "QX4TZ9"), sharesBooking = true)
        val back = there.copy(date = there.date.copy(day = LocalDate(2027, 3, 14)))
        assertNotEquals(there.uid(), back.uid())
        val moved = there.date.movedTo(LocalDate(2027, 3, 13), time, TimeZone.UTC)
        assertEquals(there.uid(), there.copy(date = moved).uid())
    }

    @Test
    fun aFileAloneNamesOneUidAndBookingDataWithAFileAlsoItsBookings() {
        val alone = date.copy(date = ticket.copy(booking = "ics:t-1", uid = "t-1")).uids("a1")
        val booked = date.copy(date = ticket.copy(booking = "QX4TZ9"))
        val both = booked.copy(date = booked.date.copy(uid = "t-1")).uids("a1")

        assertEquals(listOf("t-1", null, null), listOf(alone.ofDay, alone.ofBooking, alone.ofFile))
        assertEquals(booked.uids("a1").copy(ofFile = "t-1"), both)
    }

    @Test
    fun aBookingOfAnUnknownSenderBelongsToItsMail() {
        val booked = date.copy(date = ticket.copy(booking = "QX4TZ9"), sender = null)
        assertNotEquals(booked.uid(), booked.copy(mail = MessageKey("login", "m9")).uid())
    }
}
