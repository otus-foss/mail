package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PrefetchJob
import com.otusfoss.mail.core.remoteimages.domain.afterLoad
import com.otusfoss.mail.core.remoteimages.domain.attempting
import com.otusfoss.mail.core.remoteimages.domain.givenUp
import com.otusfoss.mail.core.remoteimages.domain.mayAttempt
import com.otusfoss.mail.core.remoteimages.domain.retained
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlin.time.Instant

/**
 * The relay route's queue of [jobs], one per message, and each login's `Email` [states] it follows.
 * One lock covers each read and change of either store, on [io], and no write ever waits on the
 * network; this queue is the only writer of both. A write about a login happens only while
 * [savedLogins] still lists it, and a job is changed only while it is still queued, so a run that
 * raced the account's removal cannot bring its data back. [version] goes up whenever the jobs
 * change, so the reader's states follow them.
 */
class PrefetchQueue(
    private val jobs: PrefetchJobs,
    private val states: DeviceStore<String, String>,
    private val savedLogins: suspend () -> Set<String>?,
    private val io: CoroutineContext,
) {
    private val lock = Mutex()
    private val writes = MutableStateFlow(0L)

    /** Goes up after every change of the jobs. */
    val version: StateFlow<Long> = writes

    suspend fun jobs(): Map<MessageKey, PrefetchJob> = lock.withLock { withContext(io) { jobs.read() } }

    suspend fun states(): Map<String, String> = withContext(io) { states.read() }

    /** Forgets every job and state, as the route went back to direct, so turning it on starts afresh. */
    suspend fun clear() =
        written {
            if (states.read().isNotEmpty()) states.write(emptyMap())
            jobs.changed { emptyMap() }
        }

    /**
     * Saves [loginId]'s new [state] and queues [found], keeping jobs already queued for a message and
     * at most the retained number of jobs. The jobs go first: an app that closes in between finds the
     * same mail again and keeps the jobs it has.
     */
    suspend fun discovered(
        loginId: String,
        state: String,
        found: List<PrefetchJob>,
    ) = written(loginId) {
        val changed = jobs.changed { kept -> (found.associateBy { it.key } + kept).retained() }
        val saved = states.read()
        if (saved[loginId] != state) states.write(saved + (loginId to state))
        changed
    }

    /** Replaces the job [key] with [change] of it, while the job is still queued. */
    suspend fun update(
        key: MessageKey,
        change: (PrefetchJob) -> PrefetchJob,
    ) = written(key.loginId) {
        jobs.changed { saved -> saved[key]?.let { saved + (key to change(it)) } ?: saved }
    }

    /**
     * Claims the job [key] for an attempt at [now] and returns it, counted before anything is
     * fetched: null when it is gone, not due, or its login was removed. A job without an attempt
     * left fails its waiting images instead.
     */
    suspend fun claim(
        key: MessageKey,
        now: Instant,
        random: Random,
    ): PrefetchJob? {
        var claimed: PrefetchJob? = null
        written(key.loginId) {
            jobs.changed { saved ->
                val job = saved[key]?.takeIf { it.isDue(now) } ?: return@changed saved
                claimed = job.takeIf { it.mayAttempt(now) }?.attempting(now, random)
                saved + (key to (claimed ?: job.givenUp()))
            }
        }
        return claimed
    }

    /** Records what the user's own load of [key] gave at [now], queued or not. */
    suspend fun loaded(
        key: MessageKey,
        outcomes: Map<String, FetchFailure?>,
        now: Instant,
    ) = written(key.loginId) {
        jobs.changed { saved -> (saved + (key to (saved[key] ?: loadedJob(key, now)).afterLoad(outcomes))).retained() }
    }

    /** Replaces every job with [change] of it, or drops it where [change] gives null. */
    suspend fun updateAll(change: (PrefetchJob) -> PrefetchJob?) =
        written {
            jobs.changed { saved -> saved.mapNotNull { (key, job) -> change(job)?.let { key to it } }.toMap() }
        }

    /** Drops every job and the state of [loginId], when its account is removed. */
    suspend fun forget(loginId: String) =
        written {
            val saved = states.read()
            if (loginId in saved) states.write(saved - loginId)
            jobs.changed { kept -> kept.filterKeys { it.loginId != loginId } }
        }

    /**
     * Runs [write] under the lock on [io], and with [loginId] only while that login is still saved;
     * [write] says whether the jobs changed, which moves [version] on.
     */
    private suspend fun written(
        loginId: String? = null,
        write: suspend () -> Boolean,
    ) = lock.withLock {
        val saved = loginId == null || savedLogins()?.contains(loginId) == true
        if (saved && withContext(io) { write() }) writes.update { it + 1 }
    }
}

/** A record for a message the user loaded before any run queued it. */
private fun loadedJob(
    key: MessageKey,
    now: Instant,
) = PrefetchJob(key.loginId, key.emailId, emptyList(), now.toEpochMilliseconds(), now.toEpochMilliseconds())

/** Writes [change] of these jobs when it differs from them; whether it did. */
private suspend fun PrefetchJobs.changed(
    change: (Map<MessageKey, PrefetchJob>) -> Map<MessageKey, PrefetchJob>,
): Boolean {
    val saved = read()
    val next = change(saved)
    if (next != saved) write(next)
    return next != saved
}
