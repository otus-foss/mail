package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.dates.domain.ReadAhead
import com.otusfoss.mail.core.storage.decodedOrNull
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * One login's [ReadAhead], kept in its cache beside the records it speaks for. Both are lost
 * together then, and the first pass starts again. [account] is the cache bound to the login's
 * account, which refuses a write once the account was removed.
 */
internal class AheadPlace(
    val account: MailCache,
    val loginId: String,
    private val reach: () -> AheadReach,
    private val clock: Clock,
) {
    suspend fun saved(): ReadAhead? = account.value(loginId, READ_AHEAD_PLACE)?.decodedOrNull(ReadAhead.serializer())

    /** Keeps [state]; while nothing may be read, it does not move on. */
    suspend fun save(state: ReadAhead) {
        if (reach() == AheadReach.Nothing) return
        val json = JmapJson.encodeToString(ReadAhead.serializer(), state)
        account.write(loginId) { putValue(READ_AHEAD_PLACE, json) }
    }

    /** Takes [done] off the queues, and moves the newest mail seen on to the latest of [received]. */
    suspend fun finish(
        done: Collection<String>,
        received: List<Instant> = emptyList(),
    ) {
        val state = saved() ?: return
        val ids = done.toSet()
        // An imported mail can carry any date; one ahead of the clock would hide what arrives later.
        val newest = received.maxOfOrNull { minOf(it, clock.now()).toEpochMilliseconds() } ?: state.newest
        save(
            state.copy(
                newest = maxOf(state.newest, newest),
                arrived = state.arrived.filterNot { it in ids },
                older = state.older?.filterNot { it in ids },
            ),
        )
    }
}

/** The name of the cached value that holds a login's [ReadAhead]. */
internal const val READ_AHEAD_PLACE = "dates:readAhead"
