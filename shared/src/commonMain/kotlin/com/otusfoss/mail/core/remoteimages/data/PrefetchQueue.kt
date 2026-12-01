package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PrefetchJob
import com.otusfoss.mail.core.remoteimages.domain.afterLoad
import com.otusfoss.mail.core.remoteimages.domain.expired
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Instant

/**
 * The relay route's queue of [jobs], one per message, and each login's `Email` [states] it follows.
 * One lock covers each read and rewrite, and no write ever waits on the network. A write about a
 * login happens only while [savedLogins] still lists it, and a job is changed only while it is
 * still queued, so a run that raced the account's removal cannot bring its data back. [version]
 * counts the writes, so the reader's states follow them.
 */
class PrefetchQueue(
    private val jobs: DeviceStore<MessageKey, PrefetchJob>,
    private val states: DeviceStore<String, String>,
    private val savedLogins: suspend () -> Set<String>?,
    private val io: CoroutineContext,
) {
    private val lock = Mutex()
    private val writes = MutableStateFlow(0L)

    /** Goes up after every write. */
    val version: StateFlow<Long> = writes

    suspend fun jobs(): Map<MessageKey, PrefetchJob> = withContext(io) { jobs.read() }

    suspend fun states(): Map<String, String> = withContext(io) { states.read() }

    /** Forgets every job and state, as the route went back to direct, so turning it on starts afresh. */
    suspend fun clear() =
        written {
            if (jobs.read().isNotEmpty()) jobs.write(emptyMap())
            if (states.read().isNotEmpty()) states.write(emptyMap())
        }

    /** Saves [loginId]'s new [state] and queues [found], keeping jobs already queued for a message. */
    suspend fun discovered(
        loginId: String,
        state: String,
        found: List<PrefetchJob>,
    ) = written(loginId) {
        states.update { it + (loginId to state) }
        if (found.isNotEmpty()) jobs.update { saved -> found.associateBy { it.key } + saved }
    }

    /** Replaces the job [key] with [change] of it, while the job is still queued. */
    suspend fun update(
        key: MessageKey,
        change: (PrefetchJob) -> PrefetchJob,
    ) = written(key.loginId) {
        val saved = jobs.read()
        val job = saved[key]
        if (job != null) jobs.write(saved + (key to change(job)))
    }

    /** Records what the user's own load of [key] gave at [now], queued or not. */
    suspend fun loaded(
        key: MessageKey,
        outcomes: Map<String, FetchFailure?>,
        now: Instant,
    ) = written(key.loginId) {
        val saved = jobs.read()
        val job = saved[key] ?: loadedJob(key, now)
        jobs.write(saved + (key to job.afterLoad(outcomes)))
    }

    /** Drops jobs older than the retention period at [now]. */
    suspend fun trim(now: Instant) =
        written {
            val saved = jobs.read()
            val kept = saved.filterValues { !it.expired(now) }
            if (kept.size != saved.size) jobs.write(kept)
        }

    /** Drops every job and the state of [loginId], when its account is removed. */
    suspend fun forget(loginId: String) =
        written {
            jobs.update { saved -> saved.filterKeys { it.loginId != loginId } }
            states.update { it - loginId }
        }

    /** Runs [write] under the lock, and with [loginId] only while that login is still saved. */
    private suspend fun written(
        loginId: String? = null,
        write: () -> Unit,
    ) = lock.withLock {
        try {
            val saved = loginId == null || savedLogins()?.contains(loginId) == true
            if (saved) withContext(io) { write() }
        } finally {
            writes.update { it + 1 }
        }
    }
}

/** A record for a message the user loaded before any run queued it. */
private fun loadedJob(
    key: MessageKey,
    now: Instant,
) = PrefetchJob(key.loginId, key.emailId, emptyList(), now.toEpochMilliseconds(), now.toEpochMilliseconds())
