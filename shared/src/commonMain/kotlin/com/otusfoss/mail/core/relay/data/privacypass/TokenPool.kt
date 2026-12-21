package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Instant

/**
 * The [RelayTokenRecord] of each relay in [store]. Every read and write happens under one lock, and
 * every change is written before it returns.
 */
internal class TokenPool(
    private val store: DeviceStore<String, RelayTokenRecord>,
) {
    private val lock = Mutex()
    private val problemsNow = MutableStateFlow(emptyMap<String, RelayKeyProblem>())

    /** The problem of each relay that has one, as of the pool's latest read or write. */
    val problems: StateFlow<Map<String, RelayKeyProblem>> = problemsNow.asStateFlow()

    /** Reads the store once, so [problems] shows what earlier runs saved. */
    suspend fun load() {
        lock.withLock { saved() }
    }

    suspend fun record(pool: String): RelayTokenRecord = lock.withLock { saved()[pool] ?: RelayTokenRecord() }

    suspend fun update(
        pool: String,
        change: (RelayTokenRecord) -> RelayTokenRecord,
    ): RelayTokenRecord =
        lock.withLock {
            val saved = saved()
            val changed = change(saved[pool] ?: RelayTokenRecord())
            write(saved + (pool to changed))
            changed
        }

    /**
     * Removes one token and returns it, after the removal is saved, so it is never handed out twice.
     * Tokens of the oldest key go first, as that key retires first. Only tokens of keys confirmed at
     * [now] go out, and none while the relay has a problem, unless the token is [forMirror]: the
     * tunnel that fetches the key mirror spends one before the mirror can confirm anything.
     */
    suspend fun take(
        pool: String,
        forMirror: Boolean,
        now: Instant,
    ): String? =
        lock.withLock {
            val saved = saved()
            val record = saved[pool] ?: return@withLock null
            val key = record.spendableKey(forMirror, now) ?: return@withLock null
            val tokens = record.tokens.getValue(key)
            val rest = if (tokens.size > 1) record.tokens + (key to tokens.drop(1)) else record.tokens - key
            write(saved + (pool to record.copy(tokens = rest)))
            tokens.first()
        }

    private fun saved(): Map<String, RelayTokenRecord> = store.read().also(::publish)

    private fun write(values: Map<String, RelayTokenRecord>) {
        store.write(values)
        publish(values)
    }

    private fun publish(values: Map<String, RelayTokenRecord>) {
        problemsNow.value = values.mapNotNull { (pool, record) -> record.problem?.let { pool to it } }.toMap()
    }
}

/** The key whose tokens go first at [now]: the oldest one with tokens a tunnel may spend. */
private fun RelayTokenRecord.spendableKey(
    forMirror: Boolean,
    now: Instant,
): String? =
    tokens
        .filter { (id, list) -> list.isNotEmpty() && (forMirror || (problem == null && isConfirmed(id, now))) }
        .keys
        .minByOrNull { seen[it] ?: 0 }

/** This record with [issued] tokens added under the key [keyId]. */
internal fun RelayTokenRecord.withTokens(
    keyId: String,
    issued: List<String>,
): RelayTokenRecord =
    if (issued.isEmpty()) this else copy(tokens = tokens + (keyId to tokens[keyId].orEmpty() + issued))
