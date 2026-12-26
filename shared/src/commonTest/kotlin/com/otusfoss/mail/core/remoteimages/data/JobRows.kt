package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.CacheWrite
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.SparedObject
import com.otusfoss.mail.core.cache.TrimCutoffs
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PrefetchJob
import com.otusfoss.mail.core.remoteimages.domain.PrefetchQueueStore
import kotlinx.coroutines.yield

/** The rows a [PrefetchJobs] keeps, which outlive it like a database; it records opens and writes. */
internal class JobRows :
    MailCache by InMemoryMailCache(),
    PrefetchDatabase {
    private var rows = emptyMap<String, Row>()

    var opens = 0
        private set

    override var exists = false
        private set

    override fun open(): MailCache {
        opens++
        exists = true
        return this
    }

    override fun delete() {
        rows = emptyMap()
        exists = false
    }

    /** The ids each write put or removed. */
    val writes = mutableListOf<Set<String>>()

    /** Makes every write fail, as a full device does. */
    var full = false

    /** Makes every call fail, as a broken database does. */
    var broken = false

    val jobs: Map<MessageKey, PrefetchJob>
        get() =
            rows.entries.associate { (id, row) ->
                PrefetchQueueStore.key.decode(id)!! to PrefetchQueueStore.value.decode(row.text)!!
            }

    override suspend fun readAll(
        loginId: String,
        kind: CacheKind,
    ): Map<String, String> = stored { rows.filterValues { it.opens }.mapValues { it.value.text } }

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ) = stored(writing = true) {
        val batch = Batch().apply(changes)
        rows = rows + batch.put - batch.removed.toSet()
        writes.add(batch.put.keys + batch.removed)
        // The rows are saved here, but the caller does not know it yet.
        yield()
    }

    override suspend fun trim(
        kind: CacheKind,
        cutoffs: TrimCutoffs,
        spared: Map<String, SparedObject>,
    ) = stored(writing = true) { rows = rows.filterValues { it.received >= cutoffs.default } }

    /** Makes the rows so far unreadable, as losing the device's key does. */
    fun loseKey() {
        rows = rows.mapValues { it.value.copy(opens = false) }
    }

    val size get() = rows.size

    private suspend fun <T> stored(
        writing: Boolean = false,
        work: suspend () -> T,
    ): T {
        if (broken || (writing && full)) throw CacheStorageException(IllegalStateException("disk full"))
        return work()
    }

    private data class Row(
        val text: String,
        val received: Long,
        val opens: Boolean = true,
    )

    private class Batch : CacheWrite {
        val put = mutableMapOf<String, Row>()
        val removed = mutableListOf<String>()

        override fun put(
            kind: CacheKind,
            id: String,
            json: String,
            receivedMillis: Long?,
        ) {
            put[id] = Row(json, checkNotNull(receivedMillis))
        }

        override fun remove(
            kind: CacheKind,
            ids: Collection<String>,
        ) {
            removed += ids
        }

        override fun clear(kind: CacheKind) = error("The queue never clears a kind")

        override fun putValue(
            key: String,
            value: String?,
        ) = error("The queue keeps no values")
    }
}
