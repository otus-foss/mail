package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The [RelayTokenRecord] of each relay in [store]; every change is written before it returns. */
internal class TokenPool(
    private val store: DeviceStore<String, RelayTokenRecord>,
) {
    private val lock = Mutex()

    suspend fun record(pool: String): RelayTokenRecord = lock.withLock { store.read()[pool] ?: RelayTokenRecord() }

    suspend fun update(
        pool: String,
        change: (RelayTokenRecord) -> RelayTokenRecord,
    ): RelayTokenRecord =
        lock.withLock {
            val saved = store.read()
            val changed = change(saved[pool] ?: RelayTokenRecord())
            store.write(saved + (pool to changed))
            changed
        }

    /**
     * Removes one token and returns it, after the removal is saved, so it is never handed out twice.
     * Tokens of the oldest key go first, as that key retires first. Only tokens of confirmed keys go
     * out, and none while the relay has a problem, unless the token is [forMirror]: the tunnel that
     * fetches the key mirror spends one before the mirror can confirm anything.
     */
    suspend fun take(
        pool: String,
        forMirror: Boolean,
    ): String? =
        lock.withLock {
            val saved = store.read()
            val record = saved[pool] ?: return@withLock null
            val key =
                record.tokens
                    .filter { (id, tokens) -> tokens.isNotEmpty() && (forMirror || id in record.confirmed) }
                    .keys
                    .minByOrNull { record.seen[it] ?: 0 }
                    ?.takeIf { forMirror || record.problem == null }
                    ?: return@withLock null
            val tokens = record.tokens.getValue(key)
            store.write(saved + (pool to record.copy(tokens = record.tokens + (key to tokens.drop(1)))))
            tokens.first()
        }

    /** The problem of each relay that has one. */
    fun problems(): Map<String, RelayKeyProblem> =
        store
            .read()
            .mapNotNull { (pool, record) -> record.problem?.let { pool to it } }
            .toMap()
}

/** This record with [issued] tokens added under the key [keyId]. */
internal fun RelayTokenRecord.withTokens(
    keyId: String,
    issued: List<String>,
): RelayTokenRecord = copy(tokens = tokens + (keyId to tokens[keyId].orEmpty() + issued))
