package com.otusfoss.mail.core.dates.data

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The loose ways shops write a time and a status. */
class StampTest {
    private fun read(written: String): String? =
        parseStamp(written)?.let { listOfNotNull(it.day, it.time, it.offset).joinToString(" ") }

    @Test
    fun looseStampsAreRead() {
        assertEquals("2027-03-12 20:00 +01:00", read("2027-03-12T20:00:00+01"))
        assertEquals("2027-03-12 08:00", read("2027-03-12T8:00"))
        assertEquals("2027-03-12 20:00", read("20270312T200000"))
        assertEquals("2027-03-12 20:00 Z", read("20270312T2000Z"))
        assertEquals("2027-03-12 20:00", read("12.03.2027 20:00"))
        assertEquals("2027-03-02 09:00", read("2.3.2027 9:00"))
        assertEquals("2027-03-12 20:00:45 Z", read("20270312T200045Z"))
    }

    @Test
    fun whatIsNoStampIsNotRead() {
        listOf(
            "next Friday",
            "2027-13-40",
            "20270312",
            "12.03.2027",
            "31.02.2027 20:00",
            "20270312T200099",
            "",
        ).forEach {
            assertNull(read(it), it)
        }
    }

    @Test
    fun aStatusMayEndInASlash() {
        val status = ""","reservationStatus":"https://schema.org/ReservationConfirmed/""""
        assertEquals(1, bookings(concert("2027-03-12T20:00:00+01:00", status)).dates.size)
    }

    @Test
    fun aStampNothingCanReadDoesNotSilenceTheWords() {
        val words = "Your booking for 12 March 2027."
        val reader = MailDateReader(zone = { TimeZone.of("Europe/Zurich") })

        fun read(reservation: String) =
            reader
                .read(dateMail(plain = words, html = "<p>$words</p>${jsonLdMail(reservation)}"))
                .dates
                .map { "${it.kind} ${it.day}" }

        val reservation = """{"@type":"EventReservation","reservationFor":{"startDate":"next Friday"}}"""
        val stay = """{"@type":"LodgingReservation","checkinDate":"soon"}"""
        listOf(reservation, stay).forEach { assertEquals(listOf("Event 2027-03-12"), read(it), it) }
        // A cancelled one still speaks, and so does one that reads beside one that does not.
        val cancelled =
            reservation.replace(
                """"reservationFor"""",
                """"reservationStatus":"Cancelled","reservationFor"""",
            )
        assertEquals(emptyList(), read(cancelled))
        val past = """{"@type":"EventReservation","reservationFor":{"startDate":"2026-03-12"}}"""
        assertEquals(emptyList(), read("[$reservation,$past]"))
    }
}
