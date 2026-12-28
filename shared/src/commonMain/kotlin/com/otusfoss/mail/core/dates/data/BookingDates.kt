package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.CalledOff
import com.otusfoss.mail.core.dates.domain.Cancellation
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateMail
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.WrittenDate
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
 * the [mail] arrived on, and the keys of those it calls off. The texts the [mail] prints settle
 * which clock a time means, seen from the device's [zone], and with its subject whether it says
 * the booking was cancelled when the data does not. Only reservations count, since newsletters add
 * bare events, flights, and invoices to advertise.
 */
internal fun bookingDates(
    items: List<JsonObject>,
    mail: DateMail,
    zone: TimeZone,
): BookingDates {
    val arrived = mail.arrived
    val clock = BookingClock(mail.texts, zone)
    val reservations =
        items
            .asSequence()
            .flatMap { it.reservations() }
            .take(MAX_RESERVATIONS)
            .toList()
    if (reservations.isEmpty()) return BookingDates(FoundDates(), reserved = false)
    val window = arrived..arrived.plus(YEARS_AHEAD, DateTimeUnit.YEAR)
    val read = reservations.associateWith { it.date(clock) }
    val standing =
        reservations
            .filter { it.status == BookingStatus.Counts }
            .mapNotNull { reservation -> read[reservation]?.let { reservation to it } }
            .filter { (_, date) -> date.day in window }
    val booked =
        standing
            .map { (_, date) -> date }
            // Passengers on one flight, or seats for one event, come as several reservations.
            .groupBy { listOf(it.day, it.time, it.offset, it.title) }
            .values
            .map { seats -> seats.first().copy(alsoBooked = seats.drop(1).mapNotNull { it.booking }.distinct()) }
            .soonestFirst()
    // Where the data marks a cancellation itself, it says which one, and the words add nothing.
    val marked = reservations.any { it.status == BookingStatus.CalledOff }
    val withdrawn = (if (marked) emptyList() else saysCancelled(mail)).withdrawnOf(booked.map { it.day })
    val calledOff =
        reservations
            .filter {
                it.status == BookingStatus.CalledOff || withdrawn.takes(read[it]?.day ?: it.booked.start?.day)
            }.mapNotNull { it.calledOff(read[it]) }
            .distinct()
            // A booking that keeps a date that day, as read or as the item writes it, still stands.
            .filterNot { off ->
                standing.any { (reservation, date) ->
                    !withdrawn.takes(date.day) &&
                        date.booking == off.booking &&
                        (off.day == null || off.day == date.day || off.day == reservation.booked.start?.day)
                }
            }
    val reserved = reservations.any { it.status != BookingStatus.Counts || !it.booked.unreadable }
    return BookingDates(FoundDates(booked.filterNot { withdrawn.takes(it.day) }, calledOff), reserved)
}

/** What the words took back: [all] a mail books, or what it books on these [days]. */
private class Withdrawn(
    val all: Boolean,
    val days: Set<LocalDate>,
) {
    fun takes(day: LocalDate?): Boolean = all || day in days
}

/**
 * A cancellation that names a day the mail [booked] takes that day's bookings. Any other takes all of
 * them when it speaks of the whole booking, or when there is only one.
 */
private fun List<Cancellation>.withdrawnOf(booked: List<LocalDate>): Withdrawn {
    val named = map { said -> said to booked.filter { day -> said.days.any { it.names(day) } } }
    return Withdrawn(
        all = named.any { (said, days) -> days.isEmpty() && (said.whole || booked.size <= 1) },
        days = named.flatMap { (_, days) -> days }.toSet(),
    )
}

private fun WrittenDate.names(day: LocalDate): Boolean =
    readings.any { (it.year ?: day.year) == day.year && it.month == day.month.ordinal + 1 && it.day == day.day }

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

/** The day is the one of the time the text confirms, which can be the next one, else the item's. */
private fun Reservation.calledOff(read: MailDate?): CalledOff? =
    key?.let { CalledOff(it, read?.takeIf { date -> date.time != null }?.day ?: booked.start?.day) }

private const val MAX_RESERVATIONS = 50
