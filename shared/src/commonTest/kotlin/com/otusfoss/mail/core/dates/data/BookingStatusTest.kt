package com.otusfoss.mail.core.dates.data

import kotlin.test.Test
import kotlin.test.assertEquals

class BookingStatusTest {
    private val start = "2027-03-12T20:00:00+01:00"
    private val key = "TK99|the paper lanterns"

    private fun status(value: String) = concert(start, ""","reservationNumber":"TK99","reservationStatus":$value""")

    private fun event(status: String) =
        concert(start, ""","reservationNumber":"TK99"""")
            .replace(""""@type":"MusicEvent",""", """"@type":"MusicEvent","eventStatus":"$status",""")

    @Test
    fun confirmedBookingsAndThoseWithoutAStatusCount() {
        listOf(
            """"http://schema.org/ReservationConfirmed"""",
            """"https://schema.org/Confirmed"""",
            """"ReservationConfirmed"""",
            """{"@id":"schema:ReservationConfirmed"}""",
            "null",
        ).forEach { assertEquals(1, bookings(status(it)).dates.size, it) }
    }

    @Test
    fun aCancelledBookingIsCalledOffUnderTheKeyItsConfirmationHad() {
        val confirmed = bookings(concert(start, ""","reservationNumber":"tk 99""""))
        assertEquals(key, confirmed.dates.single().booking)
        listOf("ReservationCancelled", "ReservationCanceled", "Cancelled").forEach {
            val cancelled = bookings(status(""""http://schema.org/$it""""))
            assertEquals(emptyList(), cancelled.dates, it)
            assertEquals(setOf(key), cancelled.calledOff, it)
        }
    }

    @Test
    fun aPendingOrUnknownStatusGivesNothing() {
        val pending =
            """
            <div itemscope itemtype="http://schema.org/FoodEstablishmentReservation">
              <meta itemprop="reservationNumber" content="P1">
              <link itemprop="reservationStatus" href="http://schema.org/ReservationPending">
              <meta itemprop="startTime" content="2027-02-14T19:30">
            </div>
            """
        listOf(microdataMail(pending), status(""""ReservationHold""""), status("\"\"")).forEach {
            val found = bookings(it)
            assertEquals(emptyList(), found.dates, it)
            assertEquals(emptySet(), found.calledOff, it)
        }
    }

    @Test
    fun aCancelledOrPostponedEventCallsTheBookingOff() {
        listOf("http://schema.org/EventCancelled", "EventPostponed").forEach {
            val found = bookings(event(it))
            assertEquals(emptyList(), found.dates, it)
            assertEquals(setOf(key), found.calledOff, it)
        }
        listOf("EventRescheduled", "EventMovedOnline", "https://schema.org/EventScheduled").forEach {
            assertEquals(1, bookings(event(it)).dates.size, it)
        }
        assertEquals(emptyList(), bookings(event("EventMaybe")).dates)
    }

    @Test
    fun aPackagesStatusHoldsForItsParts() {
        val json =
            """{"@type":"ReservationPackage","reservationNumber":"PKG1","reservationStatus":"Cancelled",
            "subReservation":{"@type":"LodgingReservation","reservationStatus":"Confirmed",
              "reservationFor":{"name":"Hotel Exemple"},"checkinDate":"2027-09-03"}}"""
        val found = bookings(jsonLdMail(json))
        assertEquals(emptyList(), found.dates)
        assertEquals(setOf("PKG1|hotel exemple"), found.calledOff)
    }

    @Test
    fun aBookingThatStillHasADateIsNotCalledOff() {
        fun seat(status: String) =
            """{"@type":"EventReservation","reservationNumber":"TK99","reservationStatus":"$status",
            "reservationFor":{"name":"The Paper Lanterns","startDate":"$start"}}"""
        val found = bookings(jsonLdMail("[${seat("Cancelled")},${seat("Confirmed")}]"))
        assertEquals(listOf(key), found.dates.map { it.booking })
        assertEquals(emptySet(), found.calledOff)
    }
}
