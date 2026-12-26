package com.otusfoss.mail.core.cache

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

/**
 * Continues with an empty memory cache after a permanent disk failure. Server sync repopulates it;
 * the broken database is not retried until process restart. A transient lock fails only its own
 * operation. Account removal still must erase disk data.
 */
internal class RecoveringMailCache(
    private val disk: MailCache,
) : MailCache {
    private val lock = Mutex()

    @Volatile private var active = disk
    private val fallback by lazy { InMemoryMailCache() }

    override suspend fun read(
        loginId: String,
        kind: CacheKind,
        ids: Collection<String>,
    ): Map<String, String> = recovering { read(loginId, kind, ids) }

    override suspend fun held(
        loginId: String,
        kind: CacheKind,
        ids: Collection<String>,
    ): Set<String> = recovering { held(loginId, kind, ids) }

    override suspend fun readAll(
        loginId: String,
        kind: CacheKind,
    ): Map<String, String> = recovering { readAll(loginId, kind) }

    override suspend fun ids(
        loginId: String,
        kind: CacheKind,
    ): Set<String> = recovering { ids(loginId, kind) }

    override suspend fun value(
        loginId: String,
        key: String,
    ): String? = recovering { value(loginId, key) }

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ): Unit = lock.withLock { recovering(reportWriteFailure = true) { write(loginId, changes) } }

    override suspend fun trim(
        kind: CacheKind,
        cutoffs: TrimCutoffs,
        spared: Map<String, SparedObject>,
    ): Unit = lock.withLock { recovering { trim(kind, cutoffs, spared) } }

    override suspend fun sizes(): Map<String, Long> = recovering { sizes() }

    override suspend fun forget(loginId: String) {
        lock.withLock {
            if (active !== disk) active.forget(loginId)
            disk.forget(loginId)
        }
    }

    /**
     * A read calls this without a turn behind the writes, so an opened message never waits for a list
     * sync to be saved; the storage itself keeps a read and a write apart.
     */
    private suspend fun <T> recovering(
        reportWriteFailure: Boolean = false,
        operation: suspend MailCache.() -> T,
    ): T {
        val used = active
        return try {
            used.operation()
        } catch (unavailable: CacheStorageException) {
            if (unavailable.transient || used !== disk) throw unavailable
            // Every caller that finds the disk broken gets the same memory cache in its place.
            active = fallback
            val result = fallback.operation()
            if (reportWriteFailure) throw unavailable
            result
        }
    }
}
