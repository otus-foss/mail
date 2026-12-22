package com.otusfoss.mail.core.codes.domain

import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.toLocalDateTime
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * When a one-time code stops working. [lastMinute] is the minute the screens name, as in "Valid
 * until 14:32", and the code has expired once that minute is over, at [expiresAt], so nobody reads
 * "Expired at 14:32" while it still works.
 */
data class CodeEnd(
    val lastMinute: Instant,
) {
    val expiresAt: Instant get() = lastMinute + 1.minutes
}

/** The end of a code that works for [lifetime] from [arrived], counted from the arrival's minute. */
fun codeEnd(
    arrived: Instant,
    lifetime: Duration,
): CodeEnd {
    val minute = Instant.fromEpochSeconds(arrived.epochSeconds.floorDiv(SECONDS_A_MINUTE) * SECONDS_A_MINUTE)
    return CodeEnd(minute + lifetime)
}

/** Until when a list offers a code that arrived at [arrived]: to its [end], else for a day. */
fun codeOfferedUntil(
    arrived: Instant,
    end: CodeEnd?,
): Instant = end?.expiresAt ?: (arrived + UNNAMED_CODE_OFFER)

/**
 * The moment this arrival names in [zone], or null when it does not read. In the hour the clocks
 * repeat in autumn it is the later of the two moments, so a fresh code never looks expired.
 */
fun ReceivedAt.arrivalIn(zone: TimeZone): Instant? = runCatching { toLocalDateTime().latestInstant(zone) }.getOrNull()

private fun LocalDateTime.latestInstant(zone: TimeZone): Instant {
    val usual = toInstant(zone)
    return sequenceOf(usual - OFFSET_CHANGE_REACH, usual + OFFSET_CHANGE_REACH)
        .map { toInstant(zone.offsetAt(it)) }
        .filter { it.toLocalDateTime(zone) == this }
        .maxOrNull() ?: usual
}

/** How far on each side of a moment to look for the other offset the clocks had or will have. */
private val OFFSET_CHANGE_REACH = 1.days

/** How long a list offers a code whose mail names no time. */
private val UNNAMED_CODE_OFFER = 24.hours

private const val SECONDS_A_MINUTE = 60L
