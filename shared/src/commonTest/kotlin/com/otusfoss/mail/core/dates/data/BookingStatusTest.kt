package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.CalledOff
import com.otusfoss.mail.core.dates.domain.DATE_FINDER_VERSION
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.datesThatCount
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class BookingStatusTest {
    private val start = "2027-03-12T20:00:00+01:00"
    private val key = "TK99|the paper lanterns"
    private val calledOff = CalledOff(key, LocalDate(2027, 3, 12))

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
            assertEquals(listOf(calledOff), cancelled.calledOff, it)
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
            assertEquals(emptyList(), found.calledOff, it)
        }
    }

    @Test
    fun aCancelledOrPostponedEventCallsTheBookingOff() {
        listOf("http://schema.org/EventCancelled", "EventPostponed").forEach {
            val found = bookings(event(it))
            assertEquals(emptyList(), found.dates, it)
            assertEquals(listOf(calledOff), found.calledOff, it)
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
        assertEquals(listOf(CalledOff("PKG1|hotel exemple", LocalDate(2027, 9, 3))), found.calledOff)
    }

    @Test
    fun aBookingThatStillHasADateIsNotCalledOff() {
        fun seat(status: String) =
            """{"@type":"EventReservation","reservationNumber":"TK99","reservationStatus":"$status",
            "reservationFor":{"name":"The Paper Lanterns","startDate":"$start"}}"""
        val found = bookings(jsonLdMail("[${seat("Cancelled")},${seat("Confirmed")}]"))
        assertEquals(listOf(key), found.dates.map { it.booking })
        assertEquals(emptyList(), found.calledOff)
    }

    @Test
    fun oneOfTwoTrainsUnderOneNumberIsCalledOffByItsDay() {
        fun train(
            day: String,
            status: String,
        ) = """{"@type":"TrainReservation","reservationNumber":"TK99","reservationStatus":"$status","reservationFor":
            {"departureStation":{"name":"Bern"},"arrivalStation":{"name":"Basel"},"departureTime":"${day}T08:04"}}"""
        val found = bookings(jsonLdMail("[${train("2027-03-12", "Cancelled")},${train("2027-03-19", "Confirmed")}]"))
        assertEquals(listOf(LocalDate(2027, 3, 19)), found.dates.map { it.day })
        assertEquals(listOf(CalledOff("TK99|bern to basel", LocalDate(2027, 3, 12))), found.calledOff)
    }

    @Test
    fun aShowOfTwoSeatsGoesOnlyOnceBothAreCalledOff() {
        val cancelled = ""","reservationStatus":"ReservationCancelled""""

        fun seat(
            number: String,
            more: String = "",
        ) = show(start, more, number)

        fun mail(vararg seats: String) = bookings(jsonLdMail("[${seats.joinToString()}]"))

        fun datesLeft(vararg later: FoundDates): Int {
            val mails = listOf(mail(seat("TK-1"), seat("TK-2")), *later)
            val records =
                mails.indices.associate {
                    MessageKey("ada", "$it") to DateRecord(DATE_FINDER_VERSION, it.toLong(), "example.org", mails[it])
                }
            return datesThatCount(records, emptyMap())[MessageKey("ada", "0")].orEmpty().size
        }

        assertEquals(1, datesLeft(mail(seat("TK-1", cancelled))))
        assertEquals(1, datesLeft(mail(seat("TK-2", cancelled))))
        assertEquals(0, datesLeft(mail(seat("TK-1", cancelled)), mail(seat("TK-2", cancelled))))
    }
}
