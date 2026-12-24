package com.otusfoss.mail.core.dates.data

import kotlin.test.Test
import kotlin.test.assertEquals

/** A time marked as UTC is read by what the mail prints beside its day. */
class UtcBookingTest {
    private val length = Regex(""" \| \d+$""")

    private fun read(
        start: String,
        text: String,
        end: String? = null,
        zone: String = "Europe/Zurich",
    ): List<String> {
        val until = end?.let { ""","endDate":"$it"""" }.orEmpty()
        val json = """{"@type":"EventReservation","reservationFor":{"startDate":"$start"$until}}"""
        // The length of an event is not what these cases are about.
        return bookings(jsonLdMail(json), text, zone = zone).lines().map { it.replace(length, "") }
    }

    @Test
    fun aFlightFromAnotherZoneKeepsTheDayThePlacePrints() {
        // It leaves New York on the evening of 1 March.
        val text = "Departure 1 March 2027, New York, 8:30 PM"
        assertEquals(listOf("2027-03-01"), read("2027-03-02T01:30:00Z", text))
        // Without any of the three days in the text, or with two of them, the day is not sure.
        assertEquals(emptyList(), read("2027-03-02T01:30:00Z", "Departure 8:30 PM"))
        assertEquals(emptyList(), read("2027-03-02T01:30:00Z", "1 March to 2 March 2027"))
    }

    @Test
    fun theConfirmedReadingWinsOverOtherPrintedDays() {
        val text = "Booked 11.03.2027\nThank you\nfor choosing us.\nSee you soon.\nShow 13.03.2027\nat 00:30"
        assertEquals(listOf("2027-03-13 | 00:30 | +01:00"), read("2027-03-12T23:30:00Z", text))
    }

    @Test
    fun theDevicesClockCountsWhenOnlyItIsPrinted() {
        assertEquals(listOf("2027-03-12 | 20:00 | +01:00"), read("2027-03-12T19:00:00Z", "12.03.2027 Beginn 20:00"))
        assertEquals(listOf("2027-03-12 | 20:00 | +01:00"), read("2027-03-12T19:00:00+00:00", "12 March, 20:00"))
        assertEquals(listOf("2027-07-12 | 20:00 | +02:00"), read("2027-07-12T18:00:00Z", "12.07.2027 Beginn 20:00"))
        // A date that may be read either way counts for both.
        assertEquals(listOf("2027-03-12 | 20:00 | +01:00"), read("2027-03-12T19:00:00Z", "03/12/2027 at 20:00"))
    }

    @Test
    fun twoClocksBesideTheDayLeaveTheDayAlone() {
        val start = "2027-03-12T20:00:00Z"
        assertEquals(listOf("2027-03-12"), read(start, "12 March 2027\nShow 19:00, late show 20:00"))
        assertEquals(listOf("2027-03-12"), read("2027-03-12T19:00:00Z", "12.03.2027, 19:00 oder 20:00"))
        // One on the line before the day, or two lines after it, is beside it too.
        assertEquals(listOf("2027-03-12"), read(start, "Show 19:00\n12 March 2027\nShow 20:00"))
        assertEquals(listOf("2027-03-12"), read(start, "12 March 2027\nShow 20:00\nShow 19:00"))
        assertEquals(listOf("2027-03-12 | 20:00"), read(start, "12 March 2027\nShow 20:00\na\nOffice 09:00"))
    }

    @Test
    fun theArrivalOfTheLegBeforeSaysNothingAboutTheNextDay() {
        val text = "Fri 5 Mar 2027\n07:25 Zurich\n09:20 Lisbon\nFri 12 Mar 2027\n18:40 Lisbon\n22:25 Zurich"
        val back = read("2027-03-12T18:40:00+00:00", text, end = "2027-03-12T22:25:00+01:00")

        assertEquals(listOf("2027-03-12 | 18:40 | Z"), back)
    }

    @Test
    fun aDaysOwnLineSpeaksBeforeTheLinesAroundIt() {
        val start = "2027-03-12T20:00:00Z"
        assertEquals(listOf("2027-03-12 | 20:00"), read(start, "12.03.2027 20:00\n13.03.2027 18:20"))
        assertEquals(listOf("2027-03-13 | 18:20"), read("2027-03-13T18:20:00Z", "12.03.2027 20:00\n13.03.2027 18:20"))
    }

    @Test
    fun clocksForDoorsGatesDesksOrdersAndDeadlinesSayNothingAboutTheStart() {
        val start = "2027-03-12T20:00:00Z"
        listOf(
            "Doors 19:00. Show 20:00",
            "19:00 Einlass, 20:00 Uhr Beginn",
            "Einlass: 19:00 Uhr\nBeginn: 20:00 Uhr",
            "Order placed at 21:00\n20:00",
            "Bestellt am 4. Januar um 21:00\n20:00",
            "20:00\nYou can cancel until 12:00",
            "20:00\nDesk open 07:00 - 23:00",
            "20:00\nKüchenschluss 22:00",
            "20:00\nEmbarquement 19:30",
            "Online check-in 09:00\n20:00",
            "Gate 4, departure 20:00",
        ).forEach { assertEquals(listOf("2027-03-12 | 20:00"), read(start, "12 March 2027\n$it"), it) }
        // With no other clock left the time is not known, and none of these is taken for it.
        listOf(
            "19:00" to "Doors 19:00",
            "19:00" to "Doors\n19:00",
            "19:00" to "Gate closes 19:00",
            "18:00" to "Check-in desk open until 18:00",
            "21:00" to "Order placed at 21:00",
        ).forEach { (clock, text) ->
            assertEquals(listOf("2027-03-12"), read("2027-03-12T$clock:00Z", "12 March 2027\n$text"), text)
        }
        val gate = "9 July 2027\nGate closes 19:00\nZRH - VIE\n\n20:00 - 22:00"
        assertEquals(false, read("2027-07-09T18:00:00Z", gate).any { "19:00" in it })
    }

    @Test
    fun aWordThatOnlyLooksLikeOneOfThoseKeepsItsClock() {
        listOf("Summer Open Air, 20:00", "Fermata Centrale 20:00", "Gateway Hall 20:00").forEach {
            val text = "12 March 2027\n$it"
            assertEquals(listOf("2027-03-12 | 20:00"), read("2027-03-12T20:00:00Z", text), it)
        }
    }

    @Test
    fun aStaysCheckInIsItsStart() {
        val json = """{"@type":"LodgingReservation","checkinTime":"2027-03-12T15:00:00Z"}"""
        assertEquals(
            listOf("2027-03-12 | 15:00"),
            bookings(jsonLdMail(json), "Check-in: 12 March 2027 from 15:00").lines(),
        )
    }

    @Test
    fun aDeadlineForCancellingConfirmsNoDay() {
        val start = "2027-03-11T23:00:00Z"
        assertEquals(emptyList(), read(start, "Free cancellation until 11 March 2027."))
        assertEquals(listOf("2027-03-12"), read(start, "Kostenlose Stornierung bis 11.03.2027.\n\n\n12.03.2027"))
    }

    @Test
    fun theItemsOwnEndIsNoOtherClock() {
        val start = "2027-03-12T20:00:00Z"
        val end = "2027-03-12T22:00:00Z"
        assertEquals(listOf("2027-03-12 | 20:00"), read(start, "12.03.2027, 20:00 to 22:00", end))
        assertEquals(listOf("2027-03-12 | 21:00 | +01:00"), read(start, "12.03.2027, 21:00 to 23:00", end))
        // The end does not confirm the start.
        assertEquals(listOf("2027-03-12"), read(start, "12.03.2027, ends 22:00", end))
    }

    @Test
    fun oneClockForBothReadingsIsOneReading() {
        assertEquals(
            listOf("2027-01-12 | 19:00"),
            read("2027-01-12T19:00:00Z", "12.01.2027 19:00", zone = "Europe/London"),
        )
    }
}
