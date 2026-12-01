package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.messages.domain.NetworkCost
import com.otusfoss.mail.core.remoteimages.domain.PrefetchRule
import com.otusfoss.mail.core.remoteimages.domain.expired
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.domain.usesRelay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * What the prefetcher reads from the app: the Read [settings] with the image route and the remote
 * images rule, what the [network] costs, how to [wake] the platform's next run at a time, which is
 * the one schedule that counts, or stop it with null once the route went back to direct, and the
 * [clock] and [random] source it plans with. [refillTokens] tops up the relay's
 * Privacy Pass tokens when few are left; only a scheduled run that is about to fetch calls it, never
 * one a sync started.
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
 * Runs the relay route in the background. A sync only finds the images of new mail ([discover],
 * [syncFinished]); fetching happens only in [run], which the platform's scheduler calls at the next
 * due time. Opening a message never fetches; the reader only observes. A route that goes back to
 * direct forgets the queue and the states; the cached images stay until the cache's own limit drops
 * them. Data Saver holds every run back, and a metered network stops once the day's budget could not
 * cover another message.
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
    private val clock = environment.clock
    private val fetches = DueFetches(queue, discovery, downloads, logins, facts, environment)
    private val finder = MailFinder(queue, discovery, downloads, logins, environment)
    private val running = Mutex()
    private val requested = MutableStateFlow(false)

    /**
     * The scheduler's run: finds new mail, then fetches the jobs that are due, after any run in
     * progress. Returns when the next job is due, or null when none waits.
     */
    suspend fun run(): Instant? = afterwards { running.withLock { runOnce(fetching = true) } }

    /**
     * Finds new mail without fetching anything, as after a sync. A job already overdue is given a
     * new random delay instead of running now, so a sync never brings a fetch forward. Returns when
     * the next job is due.
     */
    suspend fun discover(): Instant? = afterwards { running.withLock { runOnce(fetching = false) } }

    /** Runs [work], then a sync's discovery that arrived while it held the lock, even when [work] failed. */
    private suspend fun afterwards(work: suspend () -> Instant?): Instant? =
        try {
            work()
        } finally {
            if (requested.value) syncFinished()
        }

    /**
     * Says a foreground sync finished, without waiting: [discover] in [scope], or once more after a
     * run in progress.
     */
    fun syncFinished() {
        requested.value = true
        scope.launch {
            if (!running.tryLock()) return@launch
            try {
                while (requested.compareAndSet(expect = true, update = false)) quietly { runOnce(fetching = false) }
            } finally {
                running.unlock()
            }
            if (requested.value) syncFinished()
        }
    }

    /** Runs [run] in [scope] without waiting, as the platform's own timer does at the due time. */
    fun runSoon() {
        scope.launch { quietly { run() } }
    }

    /**
     * The image route changed: going back to direct forgets the queue, the states, and when the route
     * went on at once, before any run; going to a relay finds new mail from now.
     */
    suspend fun routeChanged() {
        if (environment.settings().imageRoute.usesRelay) syncFinished() else turnOff()
    }

    private suspend fun runOnce(fetching: Boolean): Instant? {
        if (environment.settings().imageRoute.usesRelay) work(fetching)
        // The route may also have gone back to direct while this run fetched.
        if (!environment.settings().imageRoute.usesRelay) return turnOff()
        val next = fetches.next()
        if (next != null) environment.wake(next)
        return next
    }

    /** Finds new mail, then fetches what is due, or with [fetching] off only delays what is overdue. */
    private suspend fun work(fetching: Boolean) {
        val read = environment.settings()
        val now = clock.now()
        val since = facts.relaySince(now)
        queue.updateAll { job -> job.takeUnless { it.expired(now) } }
        if (environment.network.dataSaver) return
        val rule = PrefetchRule(read.remoteImages, read.allowedSenders, since)
        finder.find(rule)
        if (fetching) fetches.fetch(rule) else finder.postponeOverdue()
    }

    private suspend fun turnOff(): Instant? {
        facts.turnOff()
        queue.clear()
        environment.wake(null)
        return null
    }

    /**
     * Forgets [loginId]'s jobs, state, and cached images, when its account is removed, and stops a
     * message of it being fetched. False when some image files stayed, so a later call tries again.
     */
    suspend fun forget(loginId: String): Boolean {
        queue.forget(loginId)
        val deleted = downloads.forget(loginId)
        fetches.cancel(loginId)
        return deleted
    }
}

/** Runs [work]; a run that fails waits for the next one, and only cancellation ends one early. */
private suspend fun quietly(work: suspend () -> Unit) {
    try {
        work()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (expected: Exception) {
        // Nothing here may stop the process; the queue keeps its jobs for the next run.
    }
}
