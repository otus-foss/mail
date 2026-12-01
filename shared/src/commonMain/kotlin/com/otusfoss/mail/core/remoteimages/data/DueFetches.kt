package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGE_BYTES
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PrefetchJob
import com.otusfoss.mail.core.remoteimages.domain.PrefetchRule
import com.otusfoss.mail.core.remoteimages.domain.afterAttempt
import com.otusfoss.mail.core.settings.domain.usesRelay
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * Fetches the jobs that are due, one message after another, for the background scheduler only.
 * Right before, it asks the server again whether each message still qualifies, and drops those
 * that do not. Each job is claimed under the queue's lock, counting the attempt, before its images
 * are fetched; [cancel] stops the message of a login being removed.
 */
internal class DueFetches(
    private val queue: PrefetchQueue,
    private val discovery: JmapImageDiscovery,
    private val downloads: ImageDownloads,
    private val logins: suspend () -> List<JmapLogin>?,
    private val facts: RelayFacts,
    private val environment: PrefetchEnvironment,
) {
    private val clock = environment.clock
    private val inFlight = MutableStateFlow<Pair<String, Job>?>(null)

    /** Fetches the due jobs [rule] still allows, earliest first, while the route and the network allow. */
    suspend fun fetch(rule: PrefetchRule) {
        val due =
            queue
                .jobs()
                .values
                .filter { it.isDue(clock.now()) }
                .sortedBy { it.dueAt }
        if (due.isEmpty() || !mayFetch()) return
        environment.refillTokens()
        val allowed = stillQueued(due, rule)
        for (job in due.filter { it.key in allowed }) {
            if (!mayFetch()) return
            attempt(job)
        }
    }

    /** Claims [job], fetches its waiting images, and records what they gave. */
    private suspend fun attempt(job: PrefetchJob) {
        val claimed = queue.claim(job.key, clock.now(), environment.random) ?: return
        val outcomes = fetchCancellable(claimed) ?: return
        queue.update(claimed.key) { it.afterAttempt(outcomes) }
    }

    /**
     * When the next job is due; [HELD_BACK] from now when one is due already but the network held
     * it back, so the platform does not run again at once. Null when none waits.
     */
    suspend fun next(): Instant? {
        val now = clock.now()
        val next =
            queue
                .jobs()
                .values
                .filter { it.waiting.isNotEmpty() }
                .minOfOrNull { it.due } ?: return null
        return if (next > now) next else now + HELD_BACK
    }

    /** Stops the message of [loginId] being fetched, if any. */
    fun cancel(loginId: String) {
        inFlight.value
            ?.takeIf { (login, _) -> login == loginId }
            ?.second
            ?.cancel()
    }

    /** Whether the route still uses a relay, Data Saver is off, and a metered day's budget covers a message. */
    suspend fun mayFetch(): Boolean {
        val network = environment.network
        return when {
            !environment.settings().imageRoute.usesRelay || network.dataSaver -> false
            network.metered -> facts.read().meteredLeft(clock.now()) >= MAX_MESSAGE_IMAGE_BYTES
            else -> true
        }
    }

    /**
     * The keys of [due] the server says [rule] still allows. Jobs it no longer allows are dropped; a
     * login that could not be asked keeps its jobs for a later run and fetches none now.
     */
    private suspend fun stillQueued(
        due: List<PrefetchJob>,
        rule: PrefetchRule,
    ): Set<MessageKey> {
        val saved = logins().orEmpty().associateBy { it.id }
        val answers =
            due.groupBy { it.loginId }.mapNotNull { (loginId, jobs) ->
                val login = saved[loginId] ?: return@mapNotNull null
                val allowed = discovery.stillQueued(login, jobs.map { it.emailId }, rule) ?: return@mapNotNull null
                jobs.map { it.key } to allowed.map { MessageKey(loginId, it) }.toSet()
            }
        val dropped = answers.flatMap { (asked, allowed) -> asked - allowed }.toSet()
        if (dropped.isNotEmpty()) queue.updateAll { job -> job.takeIf { it.key !in dropped } }
        return answers.flatMap { (_, allowed) -> allowed }.toSet()
    }

    /** [job]'s outcomes, or null when its login was removed meanwhile, which cancels the fetch. */
    private suspend fun fetchCancellable(job: PrefetchJob): Map<String, FetchFailure?>? =
        coroutineScope {
            val work = async { downloads.fetch(job.loginId, job.waiting) }
            inFlight.value = job.loginId to work
            work.join()
            inFlight.value = null
            if (work.isCancelled) null else work.await()
        }
}

/** How long a run waits before it asks again about a due job the network held back. */
private val HELD_BACK: Duration = 1.hours
