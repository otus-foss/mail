package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.CalledOff
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.messages.data.text
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject

/**
 * What a mail's booking data gives, and whether it was [reserved]: it holds a reservation of a kind
 * that counts, in whatever state.
 */
internal class BookingDates(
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
): BookingDates {
    val clock = BookingClock(texts, zone)
    val reservations =
        items
            .asSequence()
            .flatMap { it.reservations() }
            .take(MAX_RESERVATIONS)
            .toList()
    val window = arrived..arrived.plus(MAX_YEARS_AHEAD, DateTimeUnit.YEAR)
    val standing =
        reservations
            .filter { it.status == BookingStatus.Counts }
            .mapNotNull { reservation -> reservation.date(clock)?.let { reservation to it } }
            .filter { (_, date) -> date.day in window }
    val dates =
        standing
            .map { (_, date) -> date }
            // Passengers on one flight, or seats for one event, come as several reservations.
            .distinctBy { listOf(it.day, it.time, it.offset, it.title) }
            .sortedWith(SOONEST_FIRST)
    val calledOff =
        reservations
            .filter { it.status == BookingStatus.CalledOff }
            .mapNotNull { it.calledOff() }
            .distinct()
            // A booking that keeps a date that day, as read or as the item writes it, still stands.
            .filterNot { off ->
                standing.any { (reservation, date) ->
                    date.booking == off.booking &&
                        (off.day == null || off.day == date.day || off.day == reservation.booked.start?.day)
                }
            }
    return BookingDates(FoundDates(dates, calledOff), reserved = reservations.isNotEmpty())
}

/** By day, then time, a day without a time first. */
internal val SOONEST_FIRST: Comparator<MailDate> = compareBy<MailDate> { it.day }.thenBy { it.time }

private fun Reservation.date(clock: BookingClock): MailDate? {
    val start = booked.start ?: return null
    val overnight = type == ReservationType.LodgingReservation
    return clock.read(start, other = booked.end, overnight)?.let { read ->
        // A trip's two local clocks can lie in two time zones, so only instants measure it.
        val measured =
            !type.isTrip || (start.namesPlace && booked.end?.namesPlace == true) || readAsInstants(clock, read)
        MailDate(
            kind = DateKind.Event,
            day = read.day,
            time = read.time,
            offset = read.offset,
            minutes = lengthInMinutes(start, timed = read.time != null, booked.end).takeIf { measured },
            title = booked.title,
            booking = key,
            source = DateSource.Booking,
        )
    }
}

/** Whether both ends of this trip were read as moments on the device's clock, the start as [read]. */
private fun Reservation.readAsInstants(
    clock: BookingClock,
    read: Reading,
): Boolean = read.instant && booked.end?.let { clock.read(it, other = booked.start)?.instant } == true

private fun Reservation.calledOff(): CalledOff? = key?.let { CalledOff(it, booked.start?.day) }

private const val MAX_RESERVATIONS = 50
private const val MAX_YEARS_AHEAD = 5
