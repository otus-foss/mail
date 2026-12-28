package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.isCancellation
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.core.jmap.calendars.singleEvent
import com.otusfoss.mail.core.calendars.data.isToKeep
import com.otusfoss.mail.core.dates.domain.CalledOff
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.YEARS_AHEAD
import com.otusfoss.mail.core.dates.domain.fileBooking
import com.otusfoss.mail.core.messages.domain.displayLine
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.offsetAt
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * What the [events] the server read in a mail's calendar file give: the date of an event to keep,
 * from the day the mail [arrived] on, or the booking they call off, with its event beside it as far
 * as that reads. A time the file gives in UTC is read on the clock [here]. The sender wrote the
 * file, so what cannot be read or is out of bounds gives nothing, and this never throws.
 */
internal fun fileDates(
    events: List<CalendarEvent>,
    arrived: LocalDate,
    here: TimeZone,
): FoundDates = runCatching { events.singleEvent()?.found(arrived, here) }.getOrNull() ?: FoundDates()

private fun CalendarEvent.found(
    arrived: LocalDate,
    here: TimeZone,
): FoundDates? {
    val id = uid?.takeIf { it.length in 1..MAX_UID } ?: return null
    val window = arrived..arrived.plus(YEARS_AHEAD, DateTimeUnit.YEAR)
    // One occurrence called off says nothing of the others.
    return if (recurrenceId == null && (isCancelled || isCancellation)) {
        // The event tells which booking data is called off. One that does not read still calls off.
        val event = runCatching { date(id, here) }.getOrNull()
        FoundDates(listOfNotNull(event), calledOff = listOf(CalledOff(fileBooking(id))))
    } else {
        takeIf { it.isToKeep }?.date(id, here)?.takeIf { it.day in window }?.let { FoundDates(listOf(it)) }
    }
}

/**
 * This event as a mail's date. A time of a named place keeps that place's clock and offset. A time
 * in UTC names no place, so it is read on the clock [here], as on the invite card. A time without a
 * zone stays as written.
 */
private fun CalendarEvent.date(
    uid: String,
    here: TimeZone,
): MailDate? {
    val named = timeZone?.takeUnless { allDay }
    // An unknown zone throws, since a guess would show a wrong time.
    val own = named?.let { TimeZone.of(it) }
    // Asked for in UTC, so that both ends are moments: a local end can name either of an hour that comes twice.
    val (start, end) = period(TimeZone.UTC) ?: return null
    val begins = start.toInstant(TimeZone.UTC)
    val place = if (named in UTC_ZONES) here else own
    val shown = place?.let { begins.toLocalDateTime(it) } ?: start
    val minutes =
        if (allDay) {
            start.date.daysUntil(end.date).toLong() * A_DAY
        } else {
            (end.toInstant(TimeZone.UTC) - begins).inWholeMinutes
        }
    return MailDate(
        kind = DateKind.Event,
        day = shown.date,
        time = shown.time.takeUnless { allDay },
        offset = place?.offsetAt(begins),
        minutes = minutes.takeIf { it in 1..MAX_MINUTES }?.toInt(),
        title =
            title
                .take(MAX_TITLE_READ)
                .displayLine()
                .take(MAX_TITLE)
                .ifEmpty { null },
        booking = fileBooking(uid),
        source = DateSource.Booking,
        uid = uid,
    )
}

/** The names a file's UTC time goes by. */
internal val UTC_ZONES =
    listOf("UTC", "UCT", "Universal", "Zulu", "GMT", "GMT0", "GMT+0", "GMT-0", "Greenwich")
        .flatMapTo(mutableSetOf("Z")) { listOf(it, "Etc/$it") }

/** The longest uid taken, which calendar programs stay far below. */
private const val MAX_UID = 1_000
private const val MAX_TITLE = 200
private const val MAX_TITLE_READ = 2_000
private const val A_DAY = 24 * 60
private const val MAX_MINUTES = 366L * A_DAY
