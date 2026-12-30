package com.otusfoss.mail.core.messages.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * What [load] read for each key, so only the first ask waits for the server. A value older than
 * [maxAge] still answers at once, while a new one loads behind it for the next ask. Everyone asking
 * for a key shares one load, which runs in [scope]: a caller that leaves, as each typed letter
 * does, does not stop it. A load that gives null is not kept.
 */
internal class KeptLoads<K, V : Any>(
    private val maxAge: Duration,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val load: suspend (K) -> V?,
) {
    private val lock = Mutex()
    private val kept = mutableMapOf<K, Kept<V>>()
    private val running = mutableMapOf<K, Deferred<V?>>()

    suspend fun of(key: K): V? {
        val (known, loading) =
            lock.withLock {
                val known = kept[key]
                val fresh = known != null && known.loadedAt.elapsedNow() < maxAge
                known to if (fresh) null else running.getOrPut(key) { start(key) }
            }
        return known?.value ?: loading?.await()
    }

    private fun start(key: K): Deferred<V?> =
        scope.async {
            try {
                load(key)?.also { loaded -> lock.withLock { kept[key] = Kept(loaded, timeSource.markNow()) } }
            } finally {
                withContext(NonCancellable) { lock.withLock { running -= key } }
            }
        }

    private class Kept<V>(
        val value: V,
        val loadedAt: TimeMark,
    )
}
