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

/** [written] as `2027-03-12`, with an optional time and offset; null for anything else. */
internal fun parseStamp(written: String): Stamp? {
    val (day, time, zone) = STAMP.matchEntire(written.trim())?.destructured ?: return null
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

private fun wholeSeconds(written: String): LocalTime =
    LocalTime.parse(written).let {
        LocalTime(it.hour, it.minute, it.second)
    }

/** An offset written as `Z`, `+01:00`, or `+0100`. */
private fun offsetOf(written: String): UtcOffset =
    UtcOffset.parse(if (written == "Z" || ':' in written) written else "${written.dropLast(2)}:${written.takeLast(2)}")

internal val MIDNIGHT = LocalTime(0, 0)
private val STAMP =
    Regex("""(\d{4}-\d{2}-\d{2})(?:[T ](\d{2}:\d{2}(?::\d{2}(?:\.\d{1,9})?)?)(Z|[+-]\d{2}:?\d{2})?)?""")
private const val MAX_DAYS = 60
private const val MINUTES_A_DAY = 24 * 60
