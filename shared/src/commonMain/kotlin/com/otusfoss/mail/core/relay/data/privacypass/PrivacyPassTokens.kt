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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * When a relay's token pool refills: below [refillBelow] tokens, [batchSize] at a time, at a random
 * delay between [minDelay] and [maxDelay]. After a failure the relay is left alone for
 * [failurePause], or as long as it asks.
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
 * happens when the relay is first used and after the pool ran dry. A refill reads the issuer
 * directory, applies the key consistency rules, fetches a batch, and has [mirror] fetch the relay's
 * independent key list (null when the relay has none) whenever the directory names a key not yet
 * confirmed. [mirror] fetches through a tunnel of the same relay, so it gets the one token it needs
 * before the mirror has confirmed its key. When it throws, the new key's tokens wait for a later
 * refill. Blinding, finalizing, and the proof of work run on [dispatcher].
 */
class PrivacyPassTokens(
    http: RelayHttp,
    store: DeviceStore<String, RelayTokenRecord>?,
    private val scope: CoroutineScope,
    private val mirror: suspend (RelayEndpoint) -> Set<String>? = { null },
    private val clock: Clock = Clock.System,
    private val random: Random = Random.Default,
    private val policy: TokenPolicy = TokenPolicy(),
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : RelayCredentials {
    private val issuer = TokenIssuer(http, dispatcher = dispatcher)
    private val pool = TokenPool(store ?: DeviceStore(InMemoryStringMapStore(), RelayTokenStore))
    private val refilling = Mutex()
    private val scheduled = MutableStateFlow(emptySet<String>())
    private val checkingMirror = MutableStateFlow(emptySet<String>())
    private val pausedUntil = MutableStateFlow(emptyMap<String, Instant>())
    private val recheckedAt = MutableStateFlow(emptyMap<String, Instant>())
    private val problems by lazy { MutableStateFlow(pool.problems()) }

    /** The relays, by [poolName], that the app stopped using because their keys look inconsistent. */
    val keyProblems: StateFlow<Map<String, RelayKeyProblem>> by lazy { problems.asStateFlow() }

    override suspend fun next(endpoint: RelayEndpoint): String? {
        if (endpoint.auth != RelayAuth.PrivacyPass) return null
        val name = endpoint.poolName
        val token = pool.take(name, forMirror = name in checkingMirror.value) ?: fetchedNow(endpoint)
        scheduleIfLow(endpoint)
        return token?.let(::tokenHeader)
    }

    /**
     * The relay refused a token. [next] removed it from the pool already; a refusal may also mean its
     * key retired, so the directory is read again soon, at most every [failurePause][TokenPolicy.failurePause].
     */
    override suspend fun rejected(
        endpoint: RelayEndpoint,
        value: String,
    ) {
        if (endpoint.auth != RelayAuth.PrivacyPass) return
        val name = endpoint.poolName
        val now = clock.now()
        val lastCheck = recheckedAt.getAndUpdate { it + (name to now) }[name]
        val due = lastCheck == null || now - lastCheck >= policy.failurePause
        if (due) scope.launch { refill(endpoint, below = Int.MAX_VALUE) }
    }

    /** Refills [endpoint]'s pool now when it is below the threshold, for a background worker. */
    suspend fun refillIfLow(endpoint: RelayEndpoint) {
        if (endpoint.auth == RelayAuth.PrivacyPass) refill(endpoint, below = policy.refillBelow)
    }

    /**
     * A token fetched right away for an empty pool; never while this relay's mirror check asks,
     * which would wait on itself.
     */
    private suspend fun fetchedNow(endpoint: RelayEndpoint): String? {
        val name = endpoint.poolName
        if (name in checkingMirror.value) return null
        refill(endpoint, below = 1)
        return pool.take(name, forMirror = false)
    }

    private suspend fun scheduleIfLow(endpoint: RelayEndpoint) {
        val name = endpoint.poolName
        val low = pool.record(name).usableCount < policy.refillBelow
        if (!low || name in scheduled.getAndUpdate { it + name }) return
        val wait = policy.minDelay + (policy.maxDelay - policy.minDelay) * random.nextDouble()
        scope.launch {
            delay(wait)
            scheduled.update { it - name }
            refill(endpoint, below = policy.refillBelow)
        }
    }

    /** One refill at a time, when fewer than [below] tokens are usable and the relay is not paused after a failure. */
    private suspend fun refill(
        endpoint: RelayEndpoint,
        below: Int,
    ) = refilling.withLock {
        val name = endpoint.poolName
        val paused = pausedUntil.value[name]?.let { clock.now() < it } == true
        if (paused || pool.record(name).usableCount >= below) return@withLock
        try {
            refresh(endpoint)
        } catch (deferred: IssuanceDeferred) {
            val until = clock.now() + (deferred.retryAfter ?: policy.failurePause)
            pausedUntil.update { it + (name to until) }
        }
    }

    private suspend fun refresh(endpoint: RelayEndpoint) {
        val name = endpoint.poolName
        val now = clock.now()
        if (!pool.record(name).mirrorRecheckDue(now)) throw IssuanceDeferred("The relay's keys are not in its mirror")
        val directory = issuer.directory(endpoint)
        val record = pool.update(name) { it.withDirectory(directory, now) }
        problems.value = pool.problems()
        val key = directory.issuingKey(now)
        if (record.problem == RelayKeyProblem.TooManyKeys || key == null) throw IssuanceDeferred("No usable relay key")
        if (record.tokenCount < policy.refillBelow) {
            // While a problem lasts, one token is enough for the tunnel that checks the mirror again.
            val count = if (record.problem == null) policy.batchSize else 1
            val issued = issuer.issue(endpoint, directory, key, count)
            pool.update(name) { it.withTokens(key.idText, issued) }
        }
        val listed = directory.keys.map { it.key.idText }.toSet()
        if (!record.confirmed.containsAll(listed) || record.problem != null) checkMirror(endpoint, listed)
    }

    private suspend fun checkMirror(
        endpoint: RelayEndpoint,
        listed: Set<String>,
    ) {
        val name = endpoint.poolName
        checkingMirror.update { it + name }
        val mirrored = runCatching { mirror(endpoint) }
        checkingMirror.update { it - name }
        val failure = mirrored.exceptionOrNull()
        if (failure is CancellationException) throw failure
        if (failure != null) throw IssuanceDeferred("The relay's key mirror could not be read", cause = failure)
        pool.update(name) { it.withMirror(listed, mirrored.getOrNull()?.let(::keyIdsOf), clock.now()) }
        problems.value = pool.problems()
    }
}

/** The name of [this] relay's pool and record: its host, and its port when that is not 443. */
val RelayEndpoint.poolName: String
    get() = if (port == HTTPS_PORT) host.lowercase() else "${host.lowercase()}:$port"

private const val HTTPS_PORT = 443
