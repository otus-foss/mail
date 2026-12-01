package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.messages.domain.NetworkCost
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGE_BYTES
import com.otusfoss.mail.core.remoteimages.domain.PrefetchRule
import com.otusfoss.mail.core.remoteimages.domain.afterAttempt
import com.otusfoss.mail.core.remoteimages.domain.newPrefetchJob
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.domain.usesRelay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * What the prefetcher reads from the app: the Read [settings] with the image route and the remote
 * images rule, what the [network] costs, how to [wake] the platform's next run at a time or stop it
 * with null, and the [clock] and [random] source it plans with. [refillTokens] tops up the relay's
 * Privacy Pass tokens when few are left; a run calls it only before fetching jobs that are due,
 * whose times are random, so a refill never follows a sync.
 */
class PrefetchEnvironment(
    val settings: () -> ReadBehavior,
    val network: NetworkCost,
    val wake: (Instant?) -> Unit,
    val clock: Clock = Clock.System,
    val random: Random = Random.Default,
    val refillTokens: suspend () -> Unit = {},
)

/**
 * Runs the relay route in the background: finds the images of new mail at sync time, and fetches
 * the messages that are due, one message after another. Never fetches when a message opens; the
 * reader only observes. A route that goes back to direct forgets the queue and the states. Data
 * Saver holds every run back, and a metered network stops once the day's budget could not cover
 * another message. Each run asks the platform to wake it at the next due time, or to stop.
 */
class ImagePrefetcher(
    private val queue: PrefetchQueue,
    private val facts: RelayFacts,
    private val discovery: JmapImageDiscovery,
    private val downloads: ImageDownloads,
    private val logins: suspend () -> List<JmapLogin>?,
    private val environment: PrefetchEnvironment,
    private val scope: CoroutineScope,
) {
    private val settings = environment.settings
    private val network = environment.network
    private val clock = environment.clock
    private val random = environment.random
    private val running = Mutex()
    private val requested = MutableStateFlow(false)

    /**
     * Finds new mail and fetches what is due, after any run in progress. Returns when the next job
     * is due, or null when none waits.
     */
    suspend fun run(): Instant? = running.withLock { runOnce() }

    /**
     * Says a foreground sync finished, without waiting: runs as [run] does in [scope], or once more
     * after a run in progress. It finds the new mail and fetches only what is already due, so a sync
     * never brings a fetch forward.
     */
    fun syncFinished() {
        requested.value = true
        scope.launch {
            if (!running.tryLock()) return@launch
            try {
                while (requested.compareAndSet(expect = true, update = false)) runOnce()
            } finally {
                running.unlock()
            }
            if (requested.value) syncFinished()
        }
    }

    private suspend fun runOnce(): Instant? {
        val read = settings()
        val now = clock.now()
        if (!read.imageRoute.usesRelay) {
            facts.turnOff()
            queue.clear()
            environment.wake(null)
            return null
        }
        val since = facts.relaySince(now)
        queue.trim(now)
        if (!network.dataSaver) {
            discover(PrefetchRule(read.remoteImages, read.allowedSenders, since))
            fetchDue()
        }
        val next = nextRun()
        environment.wake(next)
        return next
    }

    /** Queues each login's new mail; a login that fails keeps its state for the next run. */
    private suspend fun discover(rule: PrefetchRule) {
        val saved = queue.states()
        logins().orEmpty().forEach { login ->
            val found = discovery.discover(login, saved[login.id], rule) ?: return@forEach
            val now = clock.now()
            val jobs = found.images.map { (emailId, urls) -> newPrefetchJob(login.id, emailId, urls, now, random) }
            queue.discovered(login.id, found.state, jobs)
        }
    }

    /** Fetches the due jobs, earliest first, one message at a time, while the route and the network allow. */
    private suspend fun fetchDue() {
        val due =
            queue
                .jobs()
                .values
                .filter { it.isDue(clock.now()) }
                .sortedBy { it.dueAt }
        if (due.isNotEmpty() && mayFetch()) environment.refillTokens()
        for (job in due) {
            if (!mayFetch()) return
            val outcomes = downloads.fetch(job.loginId, job.waiting) ?: continue
            queue.update(job.key) { it.afterAttempt(outcomes, clock.now(), random) }
        }
    }

    /** Whether the route still uses a relay, Data Saver is off, and a metered day's budget covers a message. */
    private suspend fun mayFetch(): Boolean =
        when {
            !settings().imageRoute.usesRelay || network.dataSaver -> false
            network.metered -> facts.read().meteredLeft(clock.now()) >= MAX_MESSAGE_IMAGE_BYTES
            else -> true
        }

    /**
     * When the next job is due; [HELD_BACK] from now when one is due already but the network held
     * it back, so the platform does not run again at once.
     */
    private suspend fun nextRun(): Instant? {
        val now = clock.now()
        val next =
            queue
                .jobs()
                .values
                .filter { it.waiting.isNotEmpty() }
                .minOfOrNull { it.due } ?: return null
        return if (next > now) next else now + HELD_BACK
    }

    /**
     * Forgets [loginId]'s jobs, state, and cached images, when its account is removed. False when
     * some image files stayed, so a later call tries again.
     */
    suspend fun forget(loginId: String): Boolean {
        queue.forget(loginId)
        return downloads.forget(loginId)
    }

    private companion object {
        val HELD_BACK: Duration = 1.hours
    }
}
