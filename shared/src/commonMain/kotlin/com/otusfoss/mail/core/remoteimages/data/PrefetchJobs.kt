package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.TrimCutoffs
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PREFETCH_RETENTION
import com.otusfoss.mail.core.remoteimages.domain.PrefetchJob
import com.otusfoss.mail.core.remoteimages.domain.PrefetchQueueStore
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/**
 * The jobs of the [PrefetchQueue], one row each in the [database], so a change writes only the jobs
 * it changed. They are read once per process and then held in memory. The queue is the only caller and
 * holds its lock around every call. The database is created with the first job.
 *
 * A device that is full or busy keeps a change in memory, and the next write saves it too. The jobs
 * that an [earlier] release kept in one value move here on the first read; that value is emptied
 * only once their rows are saved, so an app that closes in between moves them again, and a row wins
 * over its older copy.
 */
class PrefetchJobs(
    private val database: PrefetchDatabase,
    private val earlier: DeviceStore<MessageKey, PrefetchJob> =
        DeviceStore(InMemoryStringMapStore(), PrefetchQueueStore),
    private val clock: Clock = Clock.System,
) {
    private var held = emptyMap<MessageKey, PrefetchJob>()

    /**
     * The jobs the [database] holds, each null while a write of it failed, since its row may be there
     * or not; null as a whole until the rows were read.
     */
    private var saved: Map<MessageKey, PrefetchJob?>? = null
    private var moved = false

    suspend fun read(): Map<MessageKey, PrefetchJob> {
        if (saved == null) storing { load() }
        return held
    }

    /** Replaces every job with [jobs]. */
    suspend fun write(jobs: Map<MessageKey, PrefetchJob>) {
        held = jobs
        storing { save() }
    }

    /** Drops every job, wherever it is kept, without opening the database; whether there was any. */
    suspend fun clear(): Boolean {
        if (held.isEmpty() && !database.exists && earlier.read().isEmpty()) return false
        held = emptyMap()
        saved = null
        storing {
            database.delete()
            earlier.commit(emptyMap())
        }
        return true
    }

    private suspend fun load() {
        val rows = if (database.exists) database.open() else null
        val texts = rows?.readAll(EVERY_LOGIN, CacheKind.ImageJob).orEmpty()
        val kept = texts.mapNotNull(::decoded).toMap()
        held = earlier.read() + kept + held
        saved = kept
        save()
        // A row that no longer opens, as after the device's key was lost, never expires otherwise.
        rows?.trim(CacheKind.ImageJob, TrimCutoffs((clock.now() - PREFETCH_RETENTION).toEpochMilliseconds()))
    }

    /** Saves what differs from the [saved] jobs in one transaction; before those are known, nothing. */
    private suspend fun save() {
        val before = saved ?: return
        val next = held
        val changed = next.filter { (key, job) -> before[key] != job }
        val gone = before.keys - next.keys
        if (changed.isNotEmpty() || gone.isNotEmpty()) {
            saved = before + changed.mapValues { null }
            database.open().write(EVERY_LOGIN) {
                changed.forEach { (key, job) -> put(CacheKind.ImageJob, idOf(key), textOf(job), job.discoveredAt) }
                remove(CacheKind.ImageJob, gone.map(::idOf))
            }
            saved = next
        }
        if (!moved) moved = earlier.read().isEmpty() || earlier.commit(emptyMap())
    }

    private companion object {
        /** The rows' login: the queue is read whole, and each row's id names its own login. */
        const val EVERY_LOGIN = ""
    }
}

private fun idOf(key: MessageKey): String = PrefetchQueueStore.key.encode(key)

private fun textOf(job: PrefetchJob): String = PrefetchQueueStore.value.encode(job)

/** The job in a row; null when it no longer reads, as in the store of earlier releases. */
private fun decoded(row: Map.Entry<String, String>): Pair<MessageKey, PrefetchJob>? {
    val key = PrefetchQueueStore.key.decode(row.key) ?: return null
    return PrefetchQueueStore.value.decode(row.value)?.let { key to it }
}

/**
 * Runs [work] to its end, so a cancelled caller never leaves it unknown what was saved. What the
 * device could not save stays in memory for the next write.
 */
private suspend fun storing(work: suspend () -> Unit) =
    withContext(NonCancellable) {
        try {
            work()
        } catch (expected: Exception) {
            // Not only a CacheStorageException: a full disk can also surface as a failed rollback.
        }
    }
