package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes

/** When a date goes into a calendar, on the device's clock. */
sealed interface DateSpan {
    /** The day it starts. */
    val firstDay: LocalDate

    /** From [start], a clock time of [zone], for [minutes] of real time. */
    data class Timed(
        val start: LocalDateTime,
        val zone: TimeZone,
        val minutes: Int,
    ) : DateSpan {
        override val firstDay: LocalDate get() = start.date
    }

    /** [days] whole days from [firstDay]. */
    data class Days(
        override val firstDay: LocalDate,
        val days: Int = 1,
    ) : DateSpan
}

/** This span on [day], at [time] when it has a time, as the user chose them. Its length stays. */
fun DateSpan.movedTo(
    day: LocalDate,
    time: LocalTime?,
): DateSpan =
    when (this) {
        is DateSpan.Days -> copy(firstDay = day)
        is DateSpan.Timed -> copy(start = LocalDateTime(day, time ?: start.time).shownIn(zone))
    }

/**
 * Where this date falls on the clock of [zone]. A deadline, like a date without a time, takes whole
 * days. A time with the place's offset is turned into [zone]; one without is taken as a clock of
 * [zone], and then ends at the printed clock too, also over a clock change.
 */
fun MailDate.span(zone: TimeZone): DateSpan {
    val clock = time.takeUnless { kind.isDeadline }
    if (clock == null) return DateSpan.Days(day, wholeDays())
    val printed = LocalDateTime(day, clock)
    val place = offset
    val length = minutes ?: AN_HOUR
    val starts = if (place == null) printed.toInstant(zone) else printed.toInstant(place)
    val ends =
        if (place == null) {
            (printed.toInstant(UtcOffset.ZERO) + length.minutes).toLocalDateTime(TimeZone.UTC).toInstant(zone)
        } else {
            starts + length.minutes
        }
    // A clock that a change skips can leave nothing between the two.
    val lasts = (ends - starts).inWholeMinutes.toInt().takeIf { it > 0 } ?: length
    return DateSpan.Timed(starts.toLocalDateTime(zone), zone, lasts)
}

private fun MailDate.wholeDays(): Int = minutes?.let { (it + A_DAY - 1) / A_DAY }?.coerceAtLeast(1) ?: 1

/** This clock as [zone] shows it, which differs for a time that a clock change skips. */
private fun LocalDateTime.shownIn(zone: TimeZone): LocalDateTime = toInstant(zone).toLocalDateTime(zone)

private const val AN_HOUR = 60
private const val A_DAY = 24 * 60
