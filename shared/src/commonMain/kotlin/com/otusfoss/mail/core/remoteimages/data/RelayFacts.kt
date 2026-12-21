package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.PREFETCH_FACTS_KEY
import com.otusfoss.mail.core.remoteimages.domain.PrefetchFacts
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Instant

/**
 * When the relay route went on, and the bytes it fetched on metered networks today, kept in
 * [store]. One lock covers each read and rewrite.
 */
class RelayFacts(
    private val store: DeviceStore<String, PrefetchFacts>,
    private val io: CoroutineContext,
) {
    private val lock = Mutex()

    suspend fun read(): PrefetchFacts = withContext(io) { store.read()[PREFETCH_FACTS_KEY] } ?: PrefetchFacts()

    /** When the relay route was turned on; the first run that sees it on records [now]. */
    suspend fun relaySince(now: Instant): Instant {
        val facts = change { it.copy(relaySince = it.relaySince ?: now.toEpochMilliseconds()) }
        return Instant.fromEpochMilliseconds(checkNotNull(facts.relaySince))
    }

    /** Forgets when the route went on, as it went back to direct. Today's metered bytes stay. */
    suspend fun turnOff() {
        change { it.copy(relaySince = null) }
    }

    /** Adds [bytes] fetched on a metered network at [now] to the day's count. */
    suspend fun charge(
        now: Instant,
        bytes: Long,
    ) {
        change { it.charged(now, bytes) }
    }

    private suspend fun change(update: (PrefetchFacts) -> PrefetchFacts): PrefetchFacts =
        lock.withLock {
            withContext(io) {
                val saved = store.read()[PREFETCH_FACTS_KEY] ?: PrefetchFacts()
                val changed = update(saved)
                if (changed != saved) store.write(mapOf(PREFETCH_FACTS_KEY to changed))
                changed
            }
        }
}
