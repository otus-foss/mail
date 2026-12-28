package com.otusfoss.mail.core.dates.data

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toInstant

/** A date, or a date and time, as booking data writes it, before the mail says which clock it means. */
internal data class Stamp(
    val day: LocalDate,
    val time: LocalTime? = null,
    val offset: UtcOffset? = null,
    /** Written with `Z`, which many shops put after a local time. */
    val zulu: Boolean = false,
) {
    /** Whether its offset is that of a place: `Z` and a zero offset often stand beside a local time. */
    val namesPlace: Boolean get() = offset != null && offset != UtcOffset.ZERO

    /** Whether it may stand for a whole day: no time, or the midnight that senders write for a day. */
    val isDay: Boolean get() = time == null || time == MIDNIGHT
}

/**
 * [written] as `2027-03-12` with an optional time and offset, the same without separators before a
 * `T`, or `12.03.2027 20:00`; null for anything else.
 */
internal fun parseStamp(written: String): Stamp? {
    val (day, time, zone) = STAMP.matchEntire(written.trim().extended())?.destructured ?: return null
    return runCatching {
        Stamp(
            LocalDate.parse(day),
            time.takeIf { it.isNotEmpty() }?.let(::wholeSeconds),
            zone.takeIf { it.isNotEmpty() }?.let(::offsetOf),
            zulu = zone == "Z",
        )
    }.getOrNull()
}

/**
 * How long something lasts that runs from [start] to [end]: between the two instants when both have
 * offsets, else between the two clocks. [timed] says whether the start's time is shown; without it,
 * only a stay of whole days has a length, which covers its first and last day. Null when [end] is
 * missing, not after the start, or more than [MAX_DAYS] away.
 */
internal fun lengthInMinutes(
    start: Stamp,
    timed: Boolean,
    end: Stamp?,
): Int? {
    if (end == null) return null
    val minutes =
        when {
            timed -> minutesBetween(start, end)
            start.isDay && end.isDay -> wholeDays(start.day, end.day)
            else -> null
        }
    return minutes?.takeIf { it > 0 }
}

private fun minutesBetween(
    start: Stamp,
    end: Stamp,
): Int? {
    val from = start.time
    val to = end.time
    if (from == null || to == null) return null
    val instants = start.offset != null && end.offset != null
    val first = LocalDateTime(start.day, from).toInstant(start.offset.takeIf { instants } ?: UtcOffset.ZERO)
    val last = LocalDateTime(end.day, to).toInstant(end.offset.takeIf { instants } ?: UtcOffset.ZERO)
    return (last - first).inWholeMinutes.takeIf { it <= MAX_DAYS * MINUTES_A_DAY }?.toInt()
}

private fun wholeDays(
    first: LocalDate,
    last: LocalDate,
): Int? = first.daysUntil(last).takeIf { it in 1..MAX_DAYS }?.let { (it + 1) * MINUTES_A_DAY }

/** The basic form `20270312T2000` and a day first `12.03.2027 20:00` written as `2027-03-12`. */
private fun String.extended(): String =
    replace(BASIC) { match ->
        val (year, month, day) = match.destructured
        val clock =
            match.groupValues
                .drop(FIRST_CLOCK_GROUP)
                .filter(String::isNotEmpty)
                .joinToString(":")
        "$year-$month-${day}T$clock"
    }.replace(DAY_FIRST) { match ->
        val (day, month, year) = match.destructured
        "$year-${month.padStart(2, '0')}-${day.padStart(2, '0')}"
    }

private fun wholeSeconds(written: String): LocalTime =
    LocalTime.parse(if (written.indexOf(':') == 1) "0$written" else written).let {
        LocalTime(it.hour, it.minute, it.second)
    }

/** An offset written as `Z`, `+01:00`, `+0100`, or `+01`. */
private fun offsetOf(written: String): UtcOffset {
    if (written == "Z") return UtcOffset.ZERO
    val digits = written.filterNot { it == ':' }
    return UtcOffset.parse("${digits.take(HOURS_END)}:${digits.drop(HOURS_END).ifEmpty { "00" }}")
}

internal val MIDNIGHT = LocalTime(0, 0)
private val STAMP =
    Regex("""(\d{4}-\d{2}-\d{2})(?:[T ](\d{1,2}:\d{2}(?::\d{2}(?:\.\d{1,9})?)?)(Z|[+-]\d{2}(?::?\d{2})?)?)?""")
private val BASIC = Regex("""^(\d{4})(\d{2})(\d{2})T(\d{2})(\d{2})(\d{2})?""")
private val DAY_FIRST = Regex("""^(\d{1,2})\.(\d{1,2})\.(\d{4})(?= \d{1,2}:\d{2})""")

/** Where [BASIC] captures the hour, after the year, the month and the day. */
private const val FIRST_CLOCK_GROUP = 4

/** The sign and the two digits of the hours. */
private const val HOURS_END = 3
private const val MAX_DAYS = 60
private const val MINUTES_A_DAY = 24 * 60
