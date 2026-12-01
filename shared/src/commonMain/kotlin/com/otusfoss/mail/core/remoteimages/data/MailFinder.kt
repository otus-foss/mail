package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.remoteimages.domain.PrefetchRule
import com.otusfoss.mail.core.remoteimages.domain.newPrefetchJob
import com.otusfoss.mail.core.remoteimages.domain.rejittered
import com.otusfoss.mail.core.remoteimages.domain.withCached

/**
 * Finds each login's new mail with [discovery] and queues it, each message at its own random time,
 * with the images the cache already holds marked as cached.
 */
internal class MailFinder(
    private val queue: PrefetchQueue,
    private val discovery: JmapImageDiscovery,
    private val downloads: ImageDownloads,
    private val logins: suspend () -> List<JmapLogin>?,
    private val environment: PrefetchEnvironment,
) {
    /** Queues each login's new mail under [rule]; a login that fails keeps its state for the next run. */
    suspend fun find(rule: PrefetchRule) {
        val saved = queue.states()
        logins().orEmpty().forEach { login ->
            val found = discovery.discover(login, saved[login.id], rule) ?: return@forEach
            val now = environment.clock.now()
            val jobs =
                found.images.map { (emailId, urls) ->
                    val held = urls.filter { downloads.cached(login.id, it) }.toSet()
                    newPrefetchJob(login.id, emailId, urls, now, environment.random).withCached(held)
                }
            queue.discovered(login.id, found.state, jobs)
        }
    }

    /** Gives every overdue job a new random delay, so a sync that finds it never fetches it at once. */
    suspend fun postponeOverdue() {
        queue.updateAll { it.rejittered(environment.clock.now(), environment.random) }
    }
}
