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
import com.otusfoss.mail.core.remoteimages.data.PrefetchTimer
import com.otusfoss.mail.core.remoteimages.data.QueuedMessageImages
import com.otusfoss.mail.core.remoteimages.data.RelayFacts
import com.otusfoss.mail.core.remoteimages.domain.MessageImages
import com.otusfoss.mail.core.remoteimages.domain.visibleImageUrls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlin.coroutines.CoroutineContext

/**
 * The relay route's parts: the background [prefetcher] the platform's hosts and foreground syncs
 * run, and the [images] the reader observes. See docs/image-relay.md. [knownPeople] reads the
 * people the user knows on a login, or null when they could not be read. Images go through the
 * relay the route names, with the relay clients built on the first fetch, and to the cache in
 * [stores]. A platform without a background scheduler gets the next due run from a timer in the
 * process.
 */
class RemoteImageServices internal constructor(
    connections: JmapConnections,
    mailboxes: Mailboxes,
    sites: ServerSites,
    knownPeople: suspend (String) -> Set<EmailAddressKey>?,
    stores: MailDeviceStores,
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
    private val kept = stores.images
    private val clearWebCache = host.clearWebCache
    private val queue = PrefetchQueue(kept.jobs, kept.states, { logins()?.map { it.id }?.toSet() }, io)
    private val facts = RelayFacts(kept.facts, io)
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val relay = ImageRelay(host.readBehavior, host.relayTokens, stores.relayTokens, scope)
    private val downloads =
        ImageDownloads(relay, kept.cache, facts, host.network, { id -> logins()?.any { it.id == id } != false })
    private val timer = PrefetchTimer(scope) { prefetcher.runSoon() }
    private val waker = host.wakeImages ?: timer::wake

    /** Fetches the images of new mail when syncs finish and when the platform wakes it. */
    val prefetcher: ImagePrefetcher =
        ImagePrefetcher(
            queue,
            facts,
            JmapImageDiscovery(connections, mailboxes, sites::find, knownPeople, ::visibleImageUrls),
            downloads,
            logins,
            PrefetchEnvironment(
                host.readBehavior,
                host.network,
                wake = { at -> waker(at) },
                refillTokens = relay::refillTokens,
            ),
            scope,
        )

    /** Each message's images on the relay route, for the reader. */
    val images: MessageImages = QueuedMessageImages(queue, downloads, host.readBehavior)

    /** A foreground sync finished; finds new mail without waiting, and never fetches. */
    fun syncFinished() = prefetcher.syncFinished()

    /** The image route changed; going back to direct forgets the queue at once. */
    suspend fun routeChanged() = prefetcher.routeChanged()

    /**
     * Forgets what the relay route keeps for [loginId], when its account is removed, which calls it
     * before and after the login goes, so an image file that could not be deleted gets a second try.
     * False when some still stayed; deleting the images of logins no longer saved at start-up
     * catches those. The web view's cache can't be told accounts apart, so all of it goes.
     */
    internal suspend fun forget(loginId: String): Boolean {
        val isForgotten = prefetcher.forget(loginId)
        clearWebCache()
        return isForgotten
    }

    /** Keeps images for [loginId] again, when its removal stopped and it stays signed in. */
    internal suspend fun restore(loginId: String) = downloads.restore(loginId)
}
