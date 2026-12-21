package com.otusfoss.mail.feature.folders.data

import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlin.math.abs
import kotlin.time.Clock

/** The device's current UTC offset as Sieve's `:zone` takes it (RFC 5260, section 4.1), such as `+0200`. */
internal fun deviceZone(): String {
    val seconds =
        TimeZone
            .currentSystemDefault()
            .offsetAt(Clock.System.now())
            .totalSeconds
    val minutes = abs(seconds) / SECONDS_PER_MINUTE
    val sign = if (seconds < 0) "-" else "+"
    val hours = (minutes / MINUTES_PER_HOUR).toString().padStart(2, '0')
    return sign + hours + (minutes % MINUTES_PER_HOUR).toString().padStart(2, '0')
}

private const val SECONDS_PER_MINUTE = 60
private const val MINUTES_PER_HOUR = 60
