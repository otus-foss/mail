package com.otusfoss.mail.core.codes.domain

import kotlin.time.Duration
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

/**
 * The end of [code] in mail that arrived at [arrived], by the lifetime the text at hand names, else
 * the one the record of the mail holds ([recorded]); null when there is neither, or no arrival.
 */
fun codeEndOf(
    arrived: Instant?,
    code: SignInCode,
    recorded: () -> Duration? = { null },
): CodeEnd? = (code.lifetime ?: recorded())?.let { lifetime -> arrived?.let { codeEnd(it, lifetime) } }

/** Until when a list offers a code that arrived at [arrived]: to its [end], else for a day. */
fun codeOfferedUntil(
    arrived: Instant,
    end: CodeEnd?,
): Instant = end?.expiresAt ?: (arrived + UNNAMED_CODE_OFFER)

/** How long a list offers a code whose mail names no time. */
private val UNNAMED_CODE_OFFER = 24.hours

private const val SECONDS_A_MINUTE = 60L
