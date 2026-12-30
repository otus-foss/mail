package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.CalledOff
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The key of a booking is what a later mail about it must give again. */
class BookingKeyTest {
    private fun flight(
        number: String,
        airline: String = "",
        booking: String = """"reservationNumber":"XK7Q2P"""",
    ) = """{"@type":"FlightReservation",$booking,"reservationFor":
        {"@type":"Flight","flightNumber":"$number"$airline,"departureTime":"2027-03-12T09:40"}}"""

    private fun keys(vararg reservations: String) = reservations.map { bookings(jsonLdMail(it)).dates.single().booking }

    @Test
    fun oneFlightIsOneLegHoweverItsNumberIsWritten() {
        val swiss = ""","airline":{"iataCode":"LX"}"""
        val written = listOf("LX 318", "LX0318", "318", "0318", "lx318")
        assertEquals(List(5) { "XK7Q2P|318" }, keys(*written.map { flight(it, swiss) }.toTypedArray()))
        // Without the airline's code, and with a code that has a digit.
        assertEquals(
            listOf("XK7Q2P|318", "XK7Q2P|123", "XK7Q2P|101", "XK7Q2P|1001"),
            keys(flight("LX318"), flight("U2 123"), flight("9W101"), flight("EZY1001")),
        )
    }

    @Test
    fun aReservationIdStandsInForTheNumber() {
        val id = """"reservationId":"ab 12""""
        assertEquals(listOf("AB12|318"), keys(flight("318", booking = id)))
        assertEquals(listOf("XK7Q2P|318"), keys(flight("318", booking = """"reservationNumber":"XK7Q2P",$id""")))
    }

    @Test
    fun withoutALegOrATitleThereIsNoKey() {
        val json =
            """{"@type":"EventReservation","reservationNumber":"TK99","reservationFor":{"startDate":"2027-03-12"}}"""
        assertEquals(listOf(null), keys(json))
        val cancelled = json.replace(""""reservationFor"""", """"reservationStatus":"Cancelled","reservationFor"""")
        assertEquals(emptyList(), bookings(jsonLdMail(cancelled)).calledOff)
    }

    @Test
    fun aCalledOffBookingNamesTheDayTheItemWrites() {
        val cancelled = flight("318", booking = """"reservationNumber":"XK7Q2P","reservationStatus":"Cancelled"""")
        assertEquals(
            listOf(CalledOff("XK7Q2P|318", LocalDate(2027, 3, 12))),
            bookings(jsonLdMail(cancelled)).calledOff,
        )
        assertEquals(
            listOf(CalledOff("XK7Q2P|318", null)),
            bookings(jsonLdMail(cancelled.replace("2027-03-12T09:40", "soon"))).calledOff,
        )
    }
}
