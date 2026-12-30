package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.relay.data.RelayHttp
import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayCredentials
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * When a relay's token pool refills: below [refillBelow] tokens, [batchSize] at a time, at a random
 * delay between [minDelay] and [maxDelay]. After a failure the relay is left alone for
 * [failurePause], doubled for each failure in a row, or as long as it asks, up to a day.
 */
class TokenPolicy(
    val refillBelow: Int = 20,
    val batchSize: Int = 50,
    val minDelay: Duration = 2.minutes,
    val maxDelay: Duration = 30.minutes,
    val failurePause: Duration = 15.minutes,
)

/**
 * The Privacy Pass credentials of each relay with [RelayAuth.PrivacyPass]: a pool of tokens per relay
 * and key, kept in [store] (a memory store when null). Each token goes to one tunnel only.
 *
 * When a relay's pool falls below [TokenPolicy.refillBelow], one refill is scheduled in [scope] at a
 * random delay, so fetching tokens and spending them on a sync do not line up in time. A pool with
 * no token at all refills at once instead, which a relay can link to the tunnels that follow; it
 * happens when the relay is first used and after the pool ran dry. A refusal reads the directory
 * again at once, to drop a retired key's tokens, and leaves fetching new ones to the schedule.
 *
 * A refill reads the issuer directory, applies the key consistency rules, and has [mirror] fetch the
 * relay's independent key mirror when it is due (protocol, "Key consistency"): when the directory
 * names a key not yet confirmed, or half a day after the last fetch. [mirror] returns the mirror
 * document, in the issuer directory format, null when the relay has none, and throws when it cannot
 * be read. With a mirror, the issuing key comes from it, and a key is usable for a day after a fetch
 * listed it; before the first fetch, and a day after the last one, the relay is not used. Without
 * one, these checks are skipped. [mirror] fetches through a tunnel of the same relay, whose CONNECT
 * must ask [next] for its token in [mirror]'s own coroutine (or one that carries its context): only
 * that tunnel may spend a token of a key the mirror has not confirmed. A token is spent once the
 * relay accepts it, even when the dial then fails; nothing is ever refunded to the pool. Blinding,
 * finalizing, and the proof of work run on [dispatcher].
 */
class PrivacyPassTokens(
    http: RelayHttp,
    store: DeviceStore<String, RelayTokenRecord>?,
    private val scope: CoroutineScope,
    mirror: suspend (RelayEndpoint) -> String? = { null },
    private val clock: Clock = Clock.System,
    private val random: Random = Random.Default,
    private val policy: TokenPolicy = TokenPolicy(),
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : RelayCredentials {
    private val pool = TokenPool(store ?: DeviceStore(InMemoryStringMapStore(), RelayTokenStore))
    private val activities = RelayActivities(clock, policy)
    private val refills =
        TokenRefill(TokenIssuer(http, dispatcher = dispatcher), pool, activities, mirror, clock, policy)

    /**
     * The relays, by [poolName], that the app stopped using because their keys look inconsistent.
     * It fills in once the store is read, in [scope], and changes with every refill.
     */
    val keyProblems: StateFlow<Map<String, RelayKeyProblem>> = pool.problems

    init {
        scope.launch(dispatcher) { pool.load() }
    }

    override suspend fun prepare(endpoint: RelayEndpoint) {
        val name = endpoint.poolName
        if (endpoint.auth != RelayAuth.PrivacyPass || name in activities.checkingMirror.value) return
        if (pool.record(name).usableCount(clock.now()) == 0) refill(endpoint, below = 1)
    }

    override suspend fun next(endpoint: RelayEndpoint): String? {
        val name = endpoint.poolName
        val token =
            when {
                endpoint.auth != RelayAuth.PrivacyPass -> null
                currentCoroutineContext()[MirrorCheck]?.pool == name -> pool.take(name, forMirror = true, clock.now())
                else -> tokenForTunnel(endpoint)
            }
        return token?.let(::tokenHeader)
    }

    /**
     * The relay refused a token, which [next] already removed. Its key may have retired, so the
     * directory is read again at once, dropping that key's tokens; new ones come on the schedule.
     */
    override suspend fun rejected(
        endpoint: RelayEndpoint,
        value: String,
    ) {
        if (endpoint.auth != RelayAuth.PrivacyPass) return
        val readDirectory = activities.refused(endpoint.poolName)
        scope.launch {
            if (readDirectory) refill(endpoint, below = Int.MAX_VALUE, issue = false)
            scheduleIfLow(endpoint)
        }
    }

    /** Refills [endpoint]'s pool now when it is below the threshold, for a background worker. */
    suspend fun refillIfLow(endpoint: RelayEndpoint) {
        if (endpoint.auth == RelayAuth.PrivacyPass) refill(endpoint, below = policy.refillBelow)
    }

    private suspend fun tokenForTunnel(endpoint: RelayEndpoint): String? {
        val token = pool.take(endpoint.poolName, forMirror = false, clock.now()) ?: fetchedNow(endpoint)
        scheduleIfLow(endpoint)
        return token
    }

    /** A token fetched right away for an empty pool; none while the relay is paused or checks its mirror. */
    private suspend fun fetchedNow(endpoint: RelayEndpoint): String? {
        val name = endpoint.poolName
        if (name in activities.checkingMirror.value || activities.isPaused(name)) return null
        refill(endpoint, below = 1)
        return pool.take(name, forMirror = false, clock.now())
    }

    private suspend fun scheduleIfLow(endpoint: RelayEndpoint) {
        val name = endpoint.poolName
        val low = pool.record(name).needsRefill(policy.refillBelow, clock.now())
        if (!low || name in activities.checkingMirror.value ||
            name in activities.scheduled.getAndUpdate { it + name }
        ) {
            return
        }
        val wait = policy.minDelay + (policy.maxDelay - policy.minDelay) * random.nextDouble()
        scope.launch {
            try {
                delay(wait)
            } finally {
                activities.scheduled.update { it - name }
            }
            refill(endpoint, below = policy.refillBelow)
        }
    }

    /**
     * One refill of a relay at a time, when fewer than [below] tokens are usable and the relay is not
     * paused. Any failure pauses the relay; a hostile answer never escapes to the caller.
     */
    private suspend fun refill(
        endpoint: RelayEndpoint,
        below: Int,
        issue: Boolean = true,
    ) {
        val name = endpoint.poolName
        activities.refillLock(name).withLock {
            if (activities.isPaused(name) || !pool.record(name).needsRefill(below, clock.now())) return@withLock
            val failure = runCatching { refills.run(endpoint, issue) }.exceptionOrNull()
            if (failure is CancellationException) throw failure
            when {
                failure != null -> activities.failed(name, (failure as? IssuanceDeferred)?.retryAfter)
                issue -> activities.succeeded(name)
            }
        }
    }
}

/** Whether fewer than [below] tokens are usable at [now], or the mirror is due before its confirmations run out. */
private fun RelayTokenRecord.needsRefill(
    below: Int,
    now: Instant,
): Boolean = usableCount(now) < below || mirrorStale(now)

/** The name of [this] relay's pool and record: its [issuerName], and its port when that is not 443. */
val RelayEndpoint.poolName: String
    get() = if (port == HTTPS_PORT) issuerName else "$issuerName:$port"

private const val HTTPS_PORT = 443
