package com.otusfoss.mail.feature.read.domain

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** How an event sits between the others of its day, by the one that matters most, [event]. */
sealed interface DayFit {
    val event: DayEvent

    data class Overlaps(
        override val event: DayEvent,
    ) : DayFit

    /** Free, [minutes] after [event] ends. */
    data class After(
        override val event: DayEvent,
        val minutes: Long,
    ) : DayFit

    /** Free, [minutes] before [event] starts. */
    data class Before(
        override val event: DayEvent,
        val minutes: Long,
    ) : DayFit
}

/**
 * How [time] fits among [events]: the first it overlaps, else the closest one before or after it.
 * Null for a whole day, or when nothing else keeps the user busy.
 */
fun dayFit(
    time: EventTime,
    events: List<DayEvent>,
): DayFit? {
    if (time.allDay) return null
    val busy = events.filter { it.busy }.sortedBy { it.time.start }
    val overlapped = busy.firstOrNull { it.time.start < time.end && it.time.end > time.start }
    return if (overlapped != null) DayFit.Overlaps(overlapped) else closest(time, busy)
}

/** The closest of [busy], sorted by start and none overlapping [time], before or after it. */
private fun closest(
    time: EventTime,
    busy: List<DayEvent>,
): DayFit? {
    val before =
        busy
            .filter { it.time.end <= time.start }
            .maxByOrNull { it.time.end }
            ?.let { DayFit.After(it, minutesBetween(it.time.end, time.start)) }
    val after =
        busy
            .firstOrNull { it.time.start >= time.end }
            ?.let { DayFit.Before(it, minutesBetween(time.end, it.time.start)) }
    return when {
        before == null -> after
        after == null || before.minutes <= after.minutes -> before
        else -> after
    }
}

/** Both are wall-clock times of neighboring events, so a clock change between them does not count. */
private fun minutesBetween(
    from: LocalDateTime,
    to: LocalDateTime,
): Long = (to.toInstant(TimeZone.UTC) - from.toInstant(TimeZone.UTC)).inWholeMinutes
