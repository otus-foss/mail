package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.CalledOff
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.messages.data.hasType
import com.otusfoss.mail.core.messages.data.text
import com.otusfoss.mail.core.messages.data.values
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject

/**
 * What a mail's booking data gives, and whether it was [reserved]: it holds a reservation of a kind
 * that counts, in whatever state.
 */
internal class Bookings(
    val found: FoundDates,
    val reserved: Boolean,
)

/**
 * The bookings among a mail's schema.org [items]: a date for each confirmed reservation from the day
 * the mail [arrived] on, and the keys of those it calls off. The [texts] the mail prints settle
 * which clock a time means, seen from the device's [zone]. Only reservations count, since
 * newsletters add bare events, flights, and invoices to advertise.
 */
internal fun bookingDates(
    items: List<JsonObject>,
    texts: List<String>,
    arrived: LocalDate,
    zone: TimeZone,
): Bookings {
    val clock = BookingClock(texts, zone)
    val reservations =
        items
            .asSequence()
            .flatMap { it.reservations() }
            .take(MAX_RESERVATIONS)
            .toList()
    val window = arrived..arrived.plus(MAX_YEARS_AHEAD, DateTimeUnit.YEAR)
    val dates =
        reservations
            .filter { it.status == BookingStatus.Counts }
            .mapNotNull { it.date(clock) }
            .filter { it.day in window }
            // Passengers on one flight, or seats for one event, come as several reservations.
            .distinctBy { listOf(it.day, it.time, it.offset, it.title) }
            .sortedWith(SOONEST_FIRST)
    val calledOff =
        reservations
            .filter { it.status == BookingStatus.CalledOff }
            .mapNotNull { it.calledOff() }
            .distinct()
            .filterNot { off -> dates.any { it.booking == off.booking && (off.day == null || it.day == off.day) } }
    return Bookings(FoundDates(dates, calledOff), reserved = reservations.isNotEmpty())
}

/** By day, then time, a day without a time first. */
internal val SOONEST_FIRST: Comparator<MailDate> = compareBy<MailDate> { it.day }.thenBy { it.time }

private class Reservation(
    val item: JsonObject,
    val type: ReservationType,
    val number: String?,
    val status: BookingStatus,
)

/** This reservation, or those inside a package, which share its number and status unless they say more. */
private fun JsonObject.reservations(
    inherited: BookingStatus = BookingStatus.Counts,
    packageNumber: String? = null,
): Sequence<Reservation> {
    val number = reservationNumber() ?: packageNumber
    val status = maxOf(inherited, reservationStatus())
    if (!hasType("ReservationPackage")) return listOfNotNull(reservation(status, number)).asSequence()
    return this["subReservation"]
        .values()
        .asSequence()
        .filterIsInstance<JsonObject>()
        .flatMap { it.reservations(status, number) }
}

/** This item as one reservation of a kind that counts, called off too when its event is. */
private fun JsonObject.reservation(
    status: BookingStatus,
    number: String?,
): Reservation? {
    val type = reservationType(this) ?: return null
    val event = child("reservationFor")?.eventStatus() ?: BookingStatus.Counts
    return Reservation(this, type, number, maxOf(status, event))
}

private fun JsonObject.reservationNumber(): String? =
    one("reservationNumber")
        .text()
        ?.filterNot { it.isWhitespace() }
        ?.uppercase()
        ?.take(NUMBER_LIMIT)
        ?.ifEmpty { null }

private fun Reservation.date(clock: BookingClock): MailDate? {
    val booked = item.booked(type)
    val start = booked.start ?: return null
    return clock.read(start)?.let { read ->
        MailDate(
            kind = DateKind.Event,
            day = read.day,
            time = read.time,
            offset = read.offset,
            minutes = lengthInMinutes(start, timed = read.time != null, booked.end),
            title = booked.title,
            booking = key(booked),
            source = DateSource.Booking,
        )
    }
}

private fun Reservation.calledOff(): CalledOff? {
    val booked = item.booked(type)
    return key(booked)?.let { CalledOff(it, booked.start?.day) }
}

/** The reservation number with the leg of the trip, or with the title when the leg has no number. */
private fun Reservation.key(booked: Booked): String? =
    number?.let { "$it|${booked.leg ?: booked.title?.lowercase().orEmpty()}" }

private const val MAX_RESERVATIONS = 50
private const val MAX_YEARS_AHEAD = 5
