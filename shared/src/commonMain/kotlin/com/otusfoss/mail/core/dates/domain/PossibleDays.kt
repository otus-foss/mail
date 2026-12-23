package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/**
 * The days [date] can mean for a date of [kind] in mail that arrived on [arrived]. Null when it
 * lies behind the arrival and so says nothing; empty when the mail contradicts itself, as with a
 * weekday that does not fit. A date with two readings keeps both, even when one has passed, since
 * the mail may well mean that one. A list of days gives the first of them that is still to come.
 */
internal fun possibleDays(
    date: WrittenDate,
    arrived: LocalDate,
    kind: DateKind,
): Set<LocalDate>? {
    // A weekday that fits proves the year, so such a date may lie a whole year ahead.
    val window = if (kind == DateKind.Renewal || date.weekdays.isNotEmpty()) YEAR_DAYS else COMING_DAYS
    val days =
        date.readings
            .filterNot { kind == DateKind.Renewal && it.justPassed(arrived) }
            .mapNotNull { it.day(arrived, window) }
    val latest = arrived.plus(YEARS_AHEAD, DateTimeUnit.YEAR)
    return days
        .takeIf { found -> found.any { it >= arrived } }
        ?.filter { it <= latest && date.fitsItsWeekday(it) }
        ?.let { found -> if (date.inTurn) listOfNotNull(found.filter { it >= arrived }.minOrNull()) else found }
        ?.toSet()
        ?.let { found -> if (found.size == 1 && !date.inTurn) date.everyReading(arrived) else found }
}

/** How far ahead a day lies tells nothing of the order "10/12/2031" is written in, so both stay. */
private fun WrittenDate.everyReading(arrived: LocalDate): Set<LocalDate> =
    readings.mapNotNull { it.day(arrived, YEAR_DAYS) }.filter(::fitsItsWeekday).toSet()

private fun WrittenDate.fitsItsWeekday(day: LocalDate): Boolean = weekdays.isEmpty() || day.dayOfWeek in weekdays

/**
 * The days that a sentence about a visit names with [date]: each of a list that is still to come, and
 * the one day of any other date. Null when they lie behind the arrival; empty for a day in doubt.
 */
internal fun daysNamed(
    date: WrittenDate,
    arrived: LocalDate,
): List<LocalDate>? {
    val each = if (date.inTurn) date.readings.map { date.copy(readings = listOf(it)) } else listOf(date)
    return each
        .mapNotNull { possibleDays(it, arrived, DateKind.Event) }
        .takeIf { it.isNotEmpty() }
        ?.mapNotNull { it.singleOrNull() }
}

/**
 * Without a year, the next such day, which must come within [window] days. Without a month, the next
 * day of that number.
 */
private fun Reading.day(
    arrived: LocalDate,
    window: Int,
): LocalDate? =
    when {
        month == null -> {
            nextDayOfMonth(arrived)
        }

        year != null -> {
            dateOrNull(year, month, day)
        }

        else -> {
            (arrived.year..arrived.year + 1)
                .mapNotNull { dateOrNull(it, month, day) }
                .firstOrNull { it >= arrived }
                ?.takeIf { arrived.daysUntil(it) <= window }
        }
    }

private fun Reading.nextDayOfMonth(arrived: LocalDate): LocalDate? =
    (0..1)
        .map { LocalDate(arrived.year, arrived.month, 1).plus(it, DateTimeUnit.MONTH) }
        .mapNotNull { dateOrNull(it.year, it.month.ordinal + 1, day) }
        .firstOrNull { it >= arrived }

/** A renewal day without a year that passed lately is that one, not the one a year on. */
private fun Reading.justPassed(arrived: LocalDate): Boolean =
    year == null &&
        month != null &&
        (arrived.year - 1..arrived.year)
            .mapNotNull { dateOrNull(it, month, day) }
            .any { it < arrived && it.daysUntil(arrived) <= LATELY_DAYS }

private const val LATELY_DAYS = 31
private const val COMING_DAYS = 184
private const val YEAR_DAYS = 366

/** The furthest ahead the finder takes a date, in years after the mail that names it. */
internal const val YEARS_AHEAD = 5
