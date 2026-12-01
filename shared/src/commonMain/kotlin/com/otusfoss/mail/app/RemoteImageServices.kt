package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.remoteimages.data.ImageDownloads
import com.otusfoss.mail.core.remoteimages.data.ImagePrefetcher
import com.otusfoss.mail.core.remoteimages.data.JmapImageDiscovery
import com.otusfoss.mail.core.remoteimages.data.PrefetchEnvironment
import com.otusfoss.mail.core.remoteimages.data.PrefetchQueue
import com.otusfoss.mail.core.remoteimages.data.QueuedMessageImages
import com.otusfoss.mail.core.remoteimages.data.RelayFacts
import com.otusfoss.mail.core.remoteimages.domain.MessageImages
import com.otusfoss.mail.core.remoteimages.domain.remoteImageUrls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The relay route's parts: the background [prefetcher] the platform's hosts and foreground syncs
 * run, and the [images] the reader observes. See docs/image-relay.md. [knownPeople] reads the
 * people the user knows on a login, or null when they could not be read. A platform without a
 * background scheduler gets the next due run from a timer in the process.
 */
class RemoteImageServices internal constructor(
    connections: JmapConnections,
    mailboxes: Mailboxes,
    sites: ServerSites,
    knownPeople: suspend (String) -> Set<EmailAddressKey>?,
    stores: ImageStores,
    host: MailPlatform,
    io: CoroutineContext,
) {
    private val logins: suspend () -> List<JmapLogin>? = {
        try {
            connections.savedLogins()
        } catch (_: LoginStoreException) {
            null
        }
    }
    private val queue = PrefetchQueue(stores.jobs, stores.states, { logins()?.map { it.id }?.toSet() }, io)
    private val facts = RelayFacts(stores.facts, io)
    private val downloads = ImageDownloads(host.imageFetcher, stores.cache, facts, host.network)
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val waker = host.wakeImages ?: ::wakeInProcess
    private var timer: Job? = null

    /** Fetches the images of new mail when syncs finish and when the platform wakes it. */
    val prefetcher: ImagePrefetcher =
        ImagePrefetcher(
            queue,
            facts,
            JmapImageDiscovery(connections, mailboxes, sites::find, knownPeople, ::remoteImageUrls),
            downloads,
            logins,
            PrefetchEnvironment(
                host.readBehavior,
                host.network,
                wake = { at -> waker(at) },
                refillTokens = host.refillRelayTokens,
            ),
            scope,
        )

    /** Each message's images on the relay route, for the reader. */
    val images: MessageImages = QueuedMessageImages(queue, downloads, host.readBehavior)

    /** A foreground sync finished; runs the prefetcher without waiting. */
    fun syncFinished() = prefetcher.syncFinished()

    /**
     * Where the platform has no background scheduler, as on iOS, runs again at [at] while the
     * process lives; null stops. Runs are serialized, so only one asks at a time.
     */
    private fun wakeInProcess(at: Instant?) {
        timer?.cancel()
        timer = at?.let { due -> scope.launch { waitUntil(due) } }
    }

    private suspend fun waitUntil(due: Instant) {
        delay(due - Clock.System.now())
        prefetcher.syncFinished()
    }

    /**
     * Forgets what the relay route keeps for [loginId], when its account is removed, which calls it
     * before and after the login goes, so an image file that could not be deleted gets a second try.
     */
    internal suspend fun forget(loginId: String) {
        prefetcher.forget(loginId)
    }
}
