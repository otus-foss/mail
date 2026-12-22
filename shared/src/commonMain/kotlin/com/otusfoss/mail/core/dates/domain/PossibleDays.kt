package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/**
 * The days [date] can mean for a date of [kind] in mail that arrived on [arrived]. Null when it
 * lies behind the arrival and so says nothing; empty when the mail contradicts itself, as with a
 * weekday that does not fit. A date with two readings keeps both, even when one has passed, since
 * the mail may well mean that one.
 */
internal fun possibleDays(
    date: WrittenDate,
    arrived: LocalDate,
    kind: DateKind,
): Set<LocalDate>? {
    val window = if (kind == DateKind.Renewal) RENEWAL_DAYS else COMING_DAYS
    val days =
        date.readings
            .filterNot { kind == DateKind.Renewal && it.justPassed(arrived) }
            .mapNotNull { it.day(arrived, window) }
    val latest = arrived.plus(YEARS_AHEAD, DateTimeUnit.YEAR)
    return days
        .takeIf { found -> found.any { it >= arrived } }
        ?.filter { it <= latest && (date.weekdays.isEmpty() || it.dayOfWeek in date.weekdays) }
        ?.toSet()
}

/** Without a year, the next such day, which must come within [window] days. */
private fun Reading.day(
    arrived: LocalDate,
    window: Int,
): LocalDate? {
    if (year != null) return dateOrNull(year, month, day)
    return (arrived.year..arrived.year + 1)
        .mapNotNull { dateOrNull(it, month, day) }
        .firstOrNull { it >= arrived }
        ?.takeIf { arrived.daysUntil(it) <= window }
}

/** A renewal day without a year that passed lately is that one, not the one a year on. */
private fun Reading.justPassed(arrived: LocalDate): Boolean =
    year == null &&
        (arrived.year - 1..arrived.year)
            .mapNotNull { dateOrNull(it, month, day) }
            .any { it < arrived && it.daysUntil(arrived) <= LATELY_DAYS }

private const val LATELY_DAYS = 31
private const val COMING_DAYS = 184
private const val RENEWAL_DAYS = 366

/** The furthest ahead the finder takes a date, in years after the mail that names it. */
internal const val YEARS_AHEAD = 5
