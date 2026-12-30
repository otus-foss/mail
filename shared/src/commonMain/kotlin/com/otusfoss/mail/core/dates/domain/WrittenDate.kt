package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/**
 * One way to read a written date. [year] is null when the date is written without one, and [month]
 * too when a weekday and a day of the month are all there is.
 */
internal data class Reading(
    val year: Int?,
    val month: Int?,
    val day: Int,
)

/** The day this gives when what it leaves out is as on [other], if there is such a day. */
internal fun Reading.near(other: LocalDate): LocalDate? =
    dateOrNull(year ?: other.year, month ?: (other.month.ordinal + 1), day)

/**
 * A date written at [range] of a line, which includes a weekday before it. It has two [readings]
 * when the day and the month could be either way round. One [inTurn] is a list of days, whose
 * readings come one after another.
 */
internal data class WrittenDate(
    val range: IntRange,
    val readings: List<Reading>,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val inTurn: Boolean = false,
)

/** The date of [year], [month] and [day], or null when the calendar has no such day. */
internal fun dateOrNull(
    year: Int,
    month: Int,
    day: Int,
): LocalDate? = runCatching { LocalDate(year, month, day) }.getOrNull()

/** A date for the readings that name a real day, or null when none does. */
internal fun writtenDate(
    range: IntRange,
    readings: List<Reading>,
): WrittenDate? =
    readings
        .filter { dateOrNull(it.year ?: LEAP_YEAR, it.month ?: 1, it.day) != null }
        .distinct()
        .takeIf { it.isNotEmpty() }
        ?.let { WrittenDate(range, it) }

/**
 * The dates on a line, in order; [folded] is the line as [com.otusfoss.mail.core.text.folded] gives it.
 * [others] are read as dates too.
 */
internal fun writtenDates(
    line: String,
    folded: String,
    others: List<WrittenDate> = emptyList(),
): List<WrittenDate> {
    val dated = withListedDays(folded, numericDates(folded) + namedDates(line, folded) + others)
    // "martedi 2, 9 e 16 febbraio" opens a list, and its first two words are no date of their own.
    val lists = dated.filter { it.inTurn }
    val byWeekday =
        weekdayDates(folded).filterNot { day -> lists.any { it.range.first in day.range } }
    return (dated + byWeekday)
        .filter { standsAlone(line, folded, it.range) }
        .sortedBy { it.range.first }
        .let(::apart)
        .let { withWeekdays(folded, it) }
}

/** Each of the [dates] with its weekday, which none takes from inside the date before it. */
private fun withWeekdays(
    folded: String,
    dates: List<WrittenDate>,
): List<WrittenDate> =
    dates.mapIndexed { index, date ->
        withWeekday(
            folded,
            date,
            dates
                .getOrNull(index - 1)
                ?.range
                ?.last
                ?.plus(1) ?: 0,
        )
    }

/** The sorted [dates] without those that overlap an earlier one. */
private fun apart(dates: List<WrittenDate>): List<WrittenDate> =
    buildList {
        dates.forEach { if (isEmpty() || it.range.first > last().range.last) add(it) }
    }

/** Whether the date at [range] is no part of something longer: a version, an address, a file name. */
private fun standsAlone(
    line: String,
    folded: String,
    range: IntRange,
): Boolean =
    !runsOnBefore(folded, range.first) && (startsASentence(line, range.last) || !runsOnAfter(folded, range.last))

/** "29 January 2027.Please pay": a full stop with no space before the next sentence. */
private fun startsASentence(
    line: String,
    last: Int,
): Boolean = line.getOrNull(last + 1) == '.' && line.getOrNull(last + 2)?.isUpperCase() == true

private fun runsOnBefore(
    text: String,
    start: Int,
): Boolean {
    val before = text.getOrNull(start - 1) ?: return false
    return when {
        before.isLetterOrDigit() || before in ALWAYS_JOINS -> true
        before in JOINS -> text.getOrNull(start - 2)?.isLetterOrDigit() == true
        else -> false
    }
}

private fun runsOnAfter(
    text: String,
    last: Int,
): Boolean {
    val after = text.getOrNull(last + 1) ?: return false
    return when {
        after.isLetterOrDigit() || after == '_' -> true

        // "29.01.-31.01." is two dates, not one longer thing.
        after == '-' && text[last] == '.' -> false

        after in JOINS -> text.getOrNull(last + 2)?.isLetterOrDigit() == true

        else -> false
    }
}

private const val LEAP_YEAR = 2000
private const val ALWAYS_JOINS = "_#+"
private const val JOINS = "./\\-"
