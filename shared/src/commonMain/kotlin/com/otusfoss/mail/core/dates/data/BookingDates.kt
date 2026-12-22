package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.CalledOff
import com.otusfoss.mail.core.dates.domain.Cancellation
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.YEARS_AHEAD
import com.otusfoss.mail.core.dates.domain.saysCancelled
import com.otusfoss.mail.core.dates.domain.soonestFirst
import com.otusfoss.mail.core.messages.data.text
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject

/**
 * What a mail's booking data gives, and whether it was [reserved]: it holds a reservation of a kind
 * that counts, in whatever state. One that would count but writes its start in a way nothing can read
 * does not, so the mail's words still speak for it.
 */
internal class BookingDates(
    val found: FoundDates,
    val reserved: Boolean,
)

/**
 * The bookings among a mail's schema.org [items]: a date for each confirmed reservation from the day
 * the mail [arrived] on, and the keys of those it calls off. The [texts] the mail prints settle
 * which clock a time means, seen from the device's [zone], and with the [subject] whether it says
 * the booking was cancelled when the data does not. Only reservations count, since newsletters add
 * bare events, flights, and invoices to advertise.
 */
internal fun bookingDates(
    items: List<JsonObject>,
    texts: List<String>,
    arrived: LocalDate,
    zone: TimeZone,
    subject: String = "",
): BookingDates {
    val clock = BookingClock(texts, zone)
    val reservations =
        items
            .asSequence()
            .flatMap { it.reservations() }
            .take(MAX_RESERVATIONS)
            .toList()
    val window = arrived..arrived.plus(YEARS_AHEAD, DateTimeUnit.YEAR)
    val standing =
        reservations
            .filter { it.status == BookingStatus.Counts }
            .mapNotNull { reservation -> reservation.date(clock)?.let { reservation to it } }
            .filter { (_, date) -> date.day in window }
    val booked =
        standing
            .map { (_, date) -> date }
            // Passengers on one flight, or seats for one event, come as several reservations.
            .distinctBy { listOf(it.day, it.time, it.offset, it.title) }
            .soonestFirst()
    val withdrawn = reservations.isNotEmpty() && saysCancelled(subject, texts).takesAll(booked.size)
    val dates = if (withdrawn) emptyList() else booked
    val calledOff =
        reservations
            .filter { withdrawn || it.status == BookingStatus.CalledOff }
            .mapNotNull { it.calledOff() }
            .distinct()
            // A booking that keeps a date that day, as read or as the item writes it, still stands.
            .filterNot { off ->
                !withdrawn &&
                    standing.any { (reservation, date) ->
                        date.booking == off.booking &&
                            (off.day == null || off.day == date.day || off.day == reservation.booked.start?.day)
                    }
            }
    val reserved = reservations.any { it.status != BookingStatus.Counts || !it.booked.unreadable }
    return BookingDates(FoundDates(dates, calledOff), reserved)
}

/** Whether what was said to be cancelled is all of the [dates] that different bookings give. */
private fun Cancellation.takesAll(dates: Int): Boolean =
    this == Cancellation.Everything || (this == Cancellation.OneThing && dates <= 1)

private fun Reservation.date(clock: BookingClock): MailDate? {
    val start = booked.start ?: return null
    return clock.read(start, other = booked.end, type)?.let { read ->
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
): Boolean = read.instant && booked.end?.let { clock.read(it, other = booked.start, type)?.instant } == true

private fun Reservation.calledOff(): CalledOff? = key?.let { CalledOff(it, booked.start?.day) }

private const val MAX_RESERVATIONS = 50
