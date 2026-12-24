package com.otusfoss.mail.testing

import kotlin.time.Duration
import kotlin.time.measureTimedValue

private const val TRIES = 3

/**
 * The value of [block], once one of up to three runs of it stays under [limit]. A single run on a
 * busy machine can take many times as long, while code that reads again from every place is slow
 * each time. [name] says what ran when none was quick enough.
 */
internal fun <T> withinTime(
    limit: Duration,
    name: String = "",
    block: () -> T,
): T {
    val took = mutableListOf<Duration>()
    val quick =
        generateSequence { measureTimedValue(block) }
            .take(TRIES)
            .onEach { took += it.duration }
            .firstOrNull { it.duration < limit }
    return checkNotNull(quick) { "$name took $took, never under $limit" }.value
}
