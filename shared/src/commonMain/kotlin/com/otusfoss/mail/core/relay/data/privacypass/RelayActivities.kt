package com.otusfoss.mail.core.relay.data.privacypass

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * What this process tracks about each relay's pool, by pool name: one refill lock per relay,
 * pauses after failures, which pools have a refill [scheduled] or a [checkingMirror] running, and
 * recent token refusals.
 */
internal class RelayActivities(
    private val clock: Clock,
    private val policy: TokenPolicy,
) {
    private val lock = Mutex()
    private val relays = mutableMapOf<String, Relay>()

    val scheduled = MutableStateFlow(emptySet<String>())
    val checkingMirror = MutableStateFlow(emptySet<String>())

    /** The lock that lets one refill of [pool] run at a time; other relays' refills do not wait for it. */
    suspend fun refillLock(pool: String): Mutex = relay(pool) { refilling }

    suspend fun isPaused(pool: String): Boolean = relay(pool) { pausedUntil?.let { clock.now() < it } == true }

    suspend fun succeeded(pool: String) = relay(pool) { failures = 0 }

    /**
     * Pauses [pool] after a failure: [TokenPolicy.failurePause], doubled for each failure in a row, at
     * least as long as the relay's [retryAfter] and at most a day.
     */
    suspend fun failed(
        pool: String,
        retryAfter: Duration?,
    ) = relay(pool) { pauseAfterFailure(retryAfter) }

    /**
     * Records that the relay refused a token of [pool]. Returns whether its directory is due for
     * another read, at most once per [TokenPolicy.failurePause] counted from the last read. After
     * [MAX_REFUSALS] refusals within that time the relay is paused instead, so an empty pool does not
     * fetch tokens it keeps refusing.
     */
    suspend fun refused(pool: String): Boolean =
        relay(pool) {
            val now = clock.now()
            refusals = refusals.filter { now - it < policy.failurePause } + now
            val repeated = refusals.size >= MAX_REFUSALS
            if (repeated) {
                refusals = emptyList()
                pauseAfterFailure(retryAfter = null)
            }
            val due = !repeated && directoryReadAt.let { it == null || now - it >= policy.failurePause }
            if (due) directoryReadAt = now
            due
        }

    private suspend fun <T> relay(
        pool: String,
        block: Relay.() -> T,
    ): T = lock.withLock { relays.getOrPut(pool, ::Relay).block() }

    private fun Relay.pauseAfterFailure(retryAfter: Duration?) {
        failures++
        val doubled = policy.failurePause * (1 shl (failures - 1).coerceAtMost(MAX_DOUBLINGS))
        pausedUntil = clock.now() + maxOf(doubled, retryAfter ?: Duration.ZERO).coerceAtMost(MAX_PAUSE)
    }

    private class Relay {
        val refilling = Mutex()
        var pausedUntil: Instant? = null
        var failures = 0
        var directoryReadAt: Instant? = null
        var refusals = emptyList<Instant>()
    }
}

/**
 * Marks the coroutine that fetches [pool]'s key mirror: only a token asked for in it may come from
 * a key the mirror has not confirmed yet, as that tunnel is what confirms it.
 */
internal class MirrorCheck(
    val pool: String,
) : AbstractCoroutineContextElement(MirrorCheck) {
    companion object Key : CoroutineContext.Key<MirrorCheck>
}

private const val MAX_REFUSALS = 3
private const val MAX_DOUBLINGS = 10
private val MAX_PAUSE = 1.days
