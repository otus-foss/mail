package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.ReadAhead
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Instant

/** Each login's [ReadAhead] on the device, changed by one writer at a time. */
internal class AheadStates(
    private val store: DeviceStore<String, ReadAhead>,
    private val reach: () -> AheadReach,
    private val clock: Clock,
) {
    private val writing = Mutex()

    fun of(loginId: String): ReadAhead? = store.read()[loginId]

    /**
     * Keeps [state] for [loginId]; while nothing may be read, no state moves on. A caller that was
     * cancelled, as the reading of a removed account is, keeps nothing, so it cannot bring back
     * what [forget] dropped.
     */
    suspend fun save(
        loginId: String,
        state: ReadAhead,
    ) = writing.withLock {
        currentCoroutineContext().ensureActive()
        if (reach() != AheadReach.Nothing) store.update { it + (loginId to state) }
    }

    /** Takes [done] off [loginId]'s queues, and moves the newest mail seen on to the latest of [received]. */
    suspend fun finish(
        loginId: String,
        done: Collection<String>,
        received: List<Instant> = emptyList(),
    ) {
        val saved = of(loginId) ?: return
        val ids = done.toSet()
        // An imported mail can carry any date; one ahead of the clock would hide what arrives later.
        val newest = received.maxOfOrNull { minOf(it, clock.now()).toEpochMilliseconds() } ?: saved.newest
        save(
            loginId,
            saved.copy(
                newest = maxOf(saved.newest, newest),
                arrived = saved.arrived.filterNot { it in ids },
                older = saved.older?.filterNot { it in ids },
            ),
        )
    }

    suspend fun forget(loginId: String) =
        writing.withLock {
            val saved = store.read()
            if (loginId in saved) store.write(saved - loginId)
        }
}
