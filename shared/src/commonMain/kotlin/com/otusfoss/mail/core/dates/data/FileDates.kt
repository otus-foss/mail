package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.mail.core.calendars.data.isCancellation
import com.otusfoss.mail.core.calendars.data.isCancelled
import com.otusfoss.mail.core.calendars.data.isToKeep
import com.otusfoss.mail.core.calendars.data.singleEvent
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
import kotlinx.datetime.offsetIn
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

/**
 * What the [events] the server read in a mail's calendar file give: the date of an event to keep,
 * from the day the mail [arrived] on, or the booking they call off. The sender wrote the file, so
 * what cannot be read or is out of bounds gives nothing, and this never throws.
 */
internal fun fileDates(
    events: List<CalendarEvent>,
    arrived: LocalDate,
): FoundDates = runCatching { events.singleEvent()?.found(arrived) }.getOrNull() ?: FoundDates()

private fun CalendarEvent.found(arrived: LocalDate): FoundDates? {
    val id = uid?.takeIf { it.length in 1..MAX_UID } ?: return null
    val window = arrived..arrived.plus(YEARS_AHEAD, DateTimeUnit.YEAR)
    // One occurrence called off says nothing of the others.
    return if (recurrenceId == null && (isCancelled || isCancellation)) {
        FoundDates(calledOff = listOf(CalledOff(fileBooking(id))))
    } else {
        takeIf { it.isToKeep }?.date(id)?.takeIf { it.day in window }?.let { FoundDates(listOf(it)) }
    }
}

/** This event as a mail's date: its own clock, with that place's offset when it names a zone. */
private fun CalendarEvent.date(uid: String): MailDate? {
    // An unknown zone throws, since a guess would show a wrong time.
    val place = timeZone?.takeUnless { allDay }?.let { TimeZone.of(it) }
    val clock = place ?: TimeZone.UTC
    val (start, end) = period(clock) ?: return null
    val minutes =
        if (allDay) {
            start.date.daysUntil(end.date).toLong() * A_DAY
        } else {
            (end.toInstant(clock) - start.toInstant(clock)).inWholeMinutes
        }
    return MailDate(
        kind = DateKind.Event,
        day = start.date,
        time = start.time.takeUnless { allDay },
        offset = place?.let { start.toInstant(it).offsetIn(it) },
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

/** The longest uid taken, which calendar programs stay far below. */
private const val MAX_UID = 1_000
private const val MAX_TITLE = 200
private const val MAX_TITLE_READ = 2_000
private const val A_DAY = 24 * 60
private const val MAX_MINUTES = 366L * A_DAY
