package com.otusfoss.mail.core.messages.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** The hour of a time named by its day alone, such as tomorrow morning or in a week. */
val MORNING = LocalTime(hour = 8, minute = 0)

/**
 * The first time Pick date and time offers at [now]: the next five-minute step at least a minute
 * ahead, so nothing in the past ever shows. It can fall on the next day.
 */
fun earliestPick(now: LocalDateTime): LocalDateTime {
    val ahead = now.toInstant(TimeZone.UTC) + 1.minutes
    // A started second counts as a whole one, or 23:59:59 would offer the midnight a second away.
    val seconds = ahead.epochSeconds + if (ahead.nanosecondsOfSecond > 0) 1 else 0
    val step = (seconds + PICK_STEP_SECONDS - 1) / PICK_STEP_SECONDS * PICK_STEP_SECONDS
    return Instant.fromEpochSeconds(step).toLocalDateTime(TimeZone.UTC)
}

/**
 * The moment this picked clock time stands for in [zone]. In the hour a clock set back shows twice,
 * it is the first of the two, or the second once the first is no longer after [now].
 */
fun LocalDateTime.instantAhead(
    now: Instant,
    zone: TimeZone = TimeZone.currentSystemDefault(),
): Instant {
    val first = toInstant(zone)
    if (first > now) return first
    val second = toInstant(zone.offsetAt(first + 1.days))
    return if (second.toLocalDateTime(zone) == this) second else first
}

/** The times of [date] between [earliest] and [latest]; the whole day on any date in between. */
fun pickableTimes(
    date: LocalDate,
    earliest: LocalDateTime,
    latest: LocalDateTime,
): ClosedRange<LocalTime> {
    val start = if (date == earliest.date) earliest.time else LocalTime(hour = 0, minute = 0)
    val end = if (date == latest.date) latest.time else LocalTime(LAST_HOUR, LAST_MINUTE)
    return start..end
}

private const val PICK_STEP_SECONDS = 5L * 60
private const val LAST_HOUR = 23
private const val LAST_MINUTE = 59
