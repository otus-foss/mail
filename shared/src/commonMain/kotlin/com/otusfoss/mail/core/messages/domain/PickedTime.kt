package com.otusfoss.mail.core.messages.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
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
    val minutes = ahead.epochSeconds / SECONDS_PER_MINUTE
    val step = (minutes + PICK_STEP_MINUTES - 1) / PICK_STEP_MINUTES * PICK_STEP_MINUTES
    return Instant.fromEpochSeconds(step * SECONDS_PER_MINUTE).toLocalDateTime(TimeZone.UTC)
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

private const val PICK_STEP_MINUTES = 5L
private const val SECONDS_PER_MINUTE = 60L
private const val LAST_HOUR = 23
private const val LAST_MINUTE = 59
