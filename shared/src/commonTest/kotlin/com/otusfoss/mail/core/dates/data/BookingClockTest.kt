package com.otusfoss.mail.core.dates.data

import kotlin.test.Test
import kotlin.test.assertEquals

class BookingClockTest {
    private fun read(
        start: String,
        vararg text: String,
        zone: String = "Europe/Zurich",
    ) = bookings(concert(start), *text, zone = zone).lines().map { it.removeSuffix(" | The Paper Lanterns") }

    @Test
    fun theClockAsWrittenCountsInEveryWayMailPrintsIt() {
        listOf("20:00", "20.00", "8:00 PM", "8pm", "8 p.m.", "20h00", "20 Uhr", "8:00\u202FPM", "Ab 20.00.").forEach {
            assertEquals(listOf("2027-03-12 | 20:00"), read("2027-03-12T20:00:00Z", "Start: $it"), it)
            assertEquals(listOf("2027-03-12 | 20:00 | Z"), read("2027-03-12T20:00:00+00:00", "Start: $it"), it)
        }
    }

    @Test
    fun pricesDatesAndOtherNumbersArePrintedTimesOfNothing() {
        listOf(
            "CHF 20.00",
            "20.00 EUR",
            "€ 20.00",
            "Total 120.00",
            "1'020.00",
            "20.00.5",
            "20 seats",
            "gate 20",
            "8 amps",
            "120:00",
        ).forEach { assertEquals(listOf("2027-03-12"), read("2027-03-12T20:00:00Z", it), it) }
        // "20.03." is a day in March, so it cannot confirm a time of 20:03.
        assertEquals(listOf("2027-03-12"), read("2027-03-12T20:03:00Z", "bis 20.03. und am 20.03.2027"))
    }

    @Test
    fun theDevicesClockCountsWhenOnlyItIsPrinted() {
        assertEquals(listOf("2027-03-12 | 20:00 | +01:00"), read("2027-03-12T19:00:00Z", "Beginn 20:00"))
        assertEquals(listOf("2027-03-12 | 20:00 | +01:00"), read("2027-03-12T19:00:00+00:00", "Beginn 20:00"))
        assertEquals(listOf("2027-07-12 | 20:00 | +02:00"), read("2027-07-12T18:00:00Z", "Beginn 20:00"))
        // The instant falls on the next day here.
        assertEquals(listOf("2027-03-13 | 00:30 | +01:00"), read("2027-03-12T23:30:00Z", "Ab 00:30 Uhr"))
    }

    @Test
    fun bothOrNeitherClockLeavesTheDayWhenItIsTheSame() {
        assertEquals(listOf("2027-03-12"), read("2027-03-12T19:00:00Z", "19:00 oder 20:00"))
        assertEquals(listOf("2027-03-12"), read("2027-03-12T19:00:00Z", "No time here"))
        assertEquals(emptyList(), read("2027-03-12T23:30:00Z", "No time here"))
        assertEquals(emptyList(), read("2027-03-12T23:30:00Z", "23:30 or 00:30"))
        // Where the device's clock is UTC, the two are one.
        assertEquals(
            listOf("2027-01-12 | 19:00"),
            read("2027-01-12T19:00:00Z", "19:00", zone = "Europe/London"),
        )
    }

    @Test
    fun midnightThatTheMailDoesNotPrintIsADay() {
        listOf("2027-03-12T00:00", "2027-03-12T00:00:00+01:00", "2027-03-12T00:00:00Z").forEach {
            assertEquals(listOf("2027-03-12"), read(it, "Open 10:00 to 20:00"), it)
            assertEquals(listOf("2027-03-12"), read(it, zone = "America/Los_Angeles"), it)
        }
        assertEquals(listOf("2027-03-12 | 00:00"), read("2027-03-12T00:00", "Departure 0:00"))
        assertEquals(listOf("2027-03-12 | 00:00 | +01:00"), read("2027-03-12T00:00+01:00", "Departure 00:00"))
        assertEquals(listOf("2027-03-12 | 00:00"), read("2027-03-12T00:00:00Z", "12 AM"))
    }

    @Test
    fun otherOffsetsAndNoOffsetStandAsWritten() {
        assertEquals(listOf("2027-03-12 | 20:00"), read("2027-03-12T20:00"))
        assertEquals(listOf("2027-03-12 | 20:00"), read("2027-03-12 20:00:00.000"))
        assertEquals(listOf("2027-03-12 | 20:00 | +01:00"), read(" 2027-03-12T20:00:00+0100 "))
        assertEquals(listOf("2027-03-12 | 20:00:30 | -03:30"), read("2027-03-12T20:00:30-03:30"))
        assertEquals(listOf("2027-03-12"), read("2027-03-12"))
    }

    @Test
    fun anythingElseIsNoDate() {
        listOf(
            "12.03.2027",
            "2027-3-12",
            "2027-02-30",
            "2027-13-01",
            "2027-03-12T24:00",
            "2027-03-12T20",
            "2027-03-12+01:00",
            "2027-03-12T20:00+25:00",
            "2027-03-12T20:00+01:75",
            "2027-03-12T20:00 CET",
            "March 12, 2027",
            "",
        ).forEach { assertEquals(emptyList(), read(it, "20:00"), it) }
    }

    @Test
    fun aStartBeforeArrivalOrYearsAheadGivesNothing() {
        assertEquals(emptyList(), read("2027-01-03"))
        assertEquals(listOf("2027-01-04"), read("2027-01-04"))
        assertEquals(listOf("2032-01-04"), read("2032-01-04"))
        assertEquals(emptyList(), read("2032-01-05"))
    }

    @Test
    fun twoDifferentStartsGiveNothing() {
        val twice =
            concert(
                "2027-03-12",
            ).replace(""""startDate"""", """"startDate":["2027-03-12","2027-03-13"],"was"""")
        assertEquals(emptyList(), bookings(twice).dates)
        val same = concert("2027-03-12").replace(""""startDate"""", """"startDate":["2027-03-12","2027-03-12"],"was"""")
        assertEquals(1, bookings(same).dates.size)
    }

    @Test
    fun aLengthNeedsALaterEndWithinSixtyDays() {
        fun minutes(
            start: String,
            end: String,
        ) = bookings(concert(start).replace(""""startDate"""", """"endDate":"$end","startDate""""))
            .dates
            .single()
            .minutes
        assertEquals(60, minutes("2027-03-12T20:00", "2027-03-12T21:00"))
        assertEquals(null, minutes("2027-03-12T20:00", "2027-03-12T20:00"))
        assertEquals(null, minutes("2027-03-12T20:00", "2027-03-12T19:00"))
        assertEquals(null, minutes("2027-03-12T20:00", "2027-05-12T21:00"))
        assertEquals(null, minutes("2027-03-12T20:00", "2027-03-13"))
        assertEquals(61 * 1440, minutes("2027-03-12", "2027-05-11"))
        assertEquals(null, minutes("2027-03-12", "2027-05-12"))
        assertEquals(null, minutes("2027-03-12", "2027-03-12"))
        // One clock has an offset and the other none, so the clocks are compared.
        assertEquals(60, minutes("2027-03-12T20:00+05:00", "2027-03-12T21:00"))
        // The clocks go forward between these two instants.
        assertEquals(120, minutes("2027-03-28T01:00:00+01:00", "2027-03-28T04:00:00+02:00"))
    }
}
