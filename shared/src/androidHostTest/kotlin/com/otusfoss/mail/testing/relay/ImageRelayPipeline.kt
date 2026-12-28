package com.otusfoss.mail.testing.relay

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.core.storage.storedName
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.relay.data.FakeRelay
import com.otusfoss.mail.core.relay.data.OkHttpBridgeClients
import com.otusfoss.mail.core.relay.data.RelayCredentialsByAuth
import com.otusfoss.mail.core.relay.data.RelayTunnels
import com.otusfoss.mail.core.relay.data.TestTls
import com.otusfoss.mail.core.relay.data.TlsRelayConnector
import com.otusfoss.mail.core.relay.data.privacypass.FakeIssuer
import com.otusfoss.mail.core.relay.data.privacypass.PrivacyPassTokens
import com.otusfoss.mail.core.relay.data.privacypass.RelayTokenStore
import com.otusfoss.mail.core.relay.data.privacypass.testPolicy
import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.remoteimages.data.FileRemoteImageCache
import com.otusfoss.mail.core.remoteimages.data.ImageDownloads
import com.otusfoss.mail.core.remoteimages.data.ImagePrefetcher
import com.otusfoss.mail.core.remoteimages.data.JmapImageDiscovery
import com.otusfoss.mail.core.remoteimages.data.PrefetchEnvironment
import com.otusfoss.mail.core.remoteimages.data.PrefetchQueue
import com.otusfoss.mail.core.remoteimages.data.PrefetchServer
import com.otusfoss.mail.core.remoteimages.data.QueuedMessageImages
import com.otusfoss.mail.core.remoteimages.data.RelayFacts
import com.otusfoss.mail.core.remoteimages.data.RelayImageFetcher
import com.otusfoss.mail.core.remoteimages.data.TestClock
import com.otusfoss.mail.core.remoteimages.data.TestMail
import com.otusfoss.mail.core.remoteimages.data.TestNetwork
import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PrefetchFactsStore
import com.otusfoss.mail.core.remoteimages.domain.PrefetchJob
import com.otusfoss.mail.core.remoteimages.domain.PrefetchQueueStore
import com.otusfoss.mail.core.remoteimages.domain.PrefetchStateStore
import com.otusfoss.mail.core.remoteimages.domain.visibleImageUrls
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.domain.usesRelay
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import java.io.Closeable
import java.io.File
import java.nio.file.Files
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The relay route end to end, for the #152 acceptance checks, from the same production parts the
 * app's `ImageRelay` and `RemoteImageServices` put together, with a test relay address and test
 * certificates in place of `ImageRelay`'s route lookup: the prefetch finds Ada's new mail on
 * [server] with the JMAP fakes the prefetch tests use, `RelayImageFetcher` sends each message
 * through `RelayTunnels` (OkHttp behind the loopback bridge, real TLS to the relay) to the TLS
 * [relay], which pipes to the recording image [host], and the images land in a
 * `FileRemoteImageCache` in a temporary folder. The relay asks for Privacy Pass tokens from the
 * fake [issuer] with [privacyPass], or else for the static token [STATIC_TOKEN]. Every TCP
 * connection the relay connector and the bridge's HTTP client open is recorded in [relaySockets]
 * and [bridgeSockets]. Each test runs in real time, while [clock] decides when jobs are due.
 *
 * Acceptance checks of mail#152 and the tests that cover them (unit tests that cover the same rule
 * in isolation in parentheses):
 * 1. Read and unread mail get the same prefetch: `PrefetchAcceptanceTest.readAndUnreadMailGetTheSamePrefetch`
 *    (`PrefetchDiscoveryTest.readAndUnreadMailAreQueuedAlike`).
 * 2. Reading cached images makes no request: `PrefetchAcceptanceTest.readingCachedImagesMakesNoRequest`.
 * 3. Opening mail with waiting, failed, or expired images neither starts nor speeds up a fetch:
 *    `ReaderAcceptanceTest` (`QueuedMessageImagesTest`, `PrefetchRunTest`).
 * 4. Relay failures leave placeholders and never go direct: `RelayFailureAcceptanceTest`
 *    (`RelayTunnelsTest`, `RelayImageFailureTest`).
 * 5. Cached images survive a restart, stay with their account, go with it, and a late fetch cannot
 *    bring them back: `CacheLifetimeAcceptanceTest` (`FileRemoteImageCacheTest`, `RemoteImageWiringTest`).
 * 6. Privacy Pass and a static token both work, and the relay sees only `CONNECT host:443`:
 *    `RelayAuthAcceptanceTest` (`TunnelOpenerTest`, `PrivacyPassTokensTest`).
 * 7. No cookies or Referer, checked redirects, malicious destinations, and size limits:
 *    `FetchSafetyAcceptanceTest` (`ImageAddressTest`, `RelayImageFetcherTest`, `RelayImageBudgetTest`,
 *    `ImageHeadersTest`, `TrackingPixelsTest`, `ImageReferencesTest` for `srcset`).
 *
 * The renderer's own network access, the WebView showing cached images with networking off, is
 * not part of this pipeline; the Read view's WebView tests cover it.
 */
internal class ImageRelayPipeline(
    val privacyPass: Boolean = false,
    others: List<JmapLogin> = emptyList(),
) : Closeable {
    val server = PrefetchServer()
    val host = RecordingImageHost()
    val relay = FakeRelay(host.port)
    val issuer = FakeIssuer()
    val logins = adaLogins(*others.toTypedArray())
    val clock = TestClock()
    var behavior = ReadBehavior(remoteImages = RemoteImages.Always, imageRoute = if (privacyPass) OTUS else OWN)
    private val root = Files.createTempDirectory("relay-images").toFile()
    private val jobMap = InMemoryStringMapStore()
    private val stateMap = InMemoryStringMapStore()
    private val factMap = InMemoryStringMapStore()
    private val tokenScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val auth = if (privacyPass) RelayAuth.PrivacyPass else RelayAuth.Static(STATIC_TOKEN)
    val relaySockets = RecordingSockets()
    val bridgeSockets = RecordingSockets()
    val endpoint = RelayEndpoint("127.0.0.1", relay.port, auth)
    private val tokens =
        PrivacyPassTokens(
            issuer,
            DeviceStore(InMemoryStringMapStore(), RelayTokenStore),
            tokenScope,
            policy = testPolicy,
        )
    val transport =
        RelayTunnels(
            RelayCredentialsByAuth(tokens),
            TlsRelayConnector(TestTls.trust("relay"), sockets = relaySockets),
            OkHttpBridgeClients(TestTls.trust("images"), bridgeSockets),
        )
    private val fetcher = RelayImageFetcher(transport, endpoint = { endpoint.takeIf { behavior.imageRoute.usesRelay } })
    private val connections = adaConnections(store = logins, api = server::answer)

    /** What one process builds; [restart] builds it again over the same stores and folder. */
    var app = App()
        private set

    inner class App {
        val cache = FileRemoteImageCache(root.path, MarkingTextCipher(), { saved(it) })
        private val queue =
            PrefetchQueue(
                DeviceStore(jobMap, PrefetchQueueStore),
                DeviceStore(stateMap, PrefetchStateStore),
                { logins.logins().map { it.id }.toSet() },
                EmptyCoroutineContext,
            )
        private val facts = RelayFacts(DeviceStore(factMap, PrefetchFactsStore), EmptyCoroutineContext)
        private val downloads = ImageDownloads(fetcher, cache, facts, TestNetwork(), ::saved, clock)
        private val discovery =
            JmapImageDiscovery(
                connections,
                Mailboxes(InMemoryMailCache()),
                { SITE },
                { emptySet() },
                ::visibleImageUrls,
            )
        val prefetcher =
            ImagePrefetcher(
                queue,
                facts,
                discovery,
                downloads,
                { connections.savedLogins() },
                PrefetchEnvironment({ behavior }, TestNetwork(), {}, clock, Random(SEED), refillTokens = ::refill),
                tokenScope,
            )
        val images = QueuedMessageImages(queue, downloads, { behavior }, clock)

        suspend fun jobs(): Map<MessageKey, PrefetchJob> = queue.jobs()
    }

    /** A new process over what the last one kept: its stores, its folder, and the same servers. */
    fun restart() {
        app = App()
    }

    /** The first run, which records when the route went on and where Ada's mail stands. */
    suspend fun start() {
        app.prefetcher.run()
    }

    /** Delivers [mail] and runs once at the current time, which finds it and fetches nothing yet. */
    suspend fun discover(vararg mail: TestMail) {
        server.deliver(*mail)
        app.prefetcher.run()
    }

    /** Moves the clock to the last job's due time and runs, as the platform's scheduler would. */
    suspend fun runDue() {
        clock.now = app
            .jobs()
            .values
            .maxOfOrNull { it.due }
            ?.let { maxOf(it, clock.now) } ?: clock.now
        app.prefetcher.run()
    }

    /** Each image of Ada's message [emailId], as the reader observes it. */
    suspend fun states(emailId: String): Map<String, ImageState> = app.images.states(MessageKey(ADA, emailId)).first()

    /** Everything the reader does with an opened message: observes it and reads each cached image. */
    suspend fun open(emailId: String) {
        states(emailId).keys.forEach { app.cache.read(ADA, it) }
    }

    /** The folder that holds [loginId]'s images. */
    fun folderOf(loginId: String): File = File(root, storedName(loginId))

    /** What reached the network, by anyone: the relay's requests and the image host's connections. */
    fun traffic(): Pair<Int, Int> = relay.requests.size to host.connections.get()

    /**
     * Checks that nothing went direct: the relay connector connected only to the relay, the HTTP
     * client only to its loopback bridge, never to the image host or the relay itself, and every
     * connection the image host saw came through a relay tunnel.
     */
    fun assertNothingWentDirect() {
        assertTrue(relaySockets.ports.all { it == relay.port }, "relay connector: ${relaySockets.connects}")
        assertTrue(bridgeSockets.connects.all { it.address.isLoopbackAddress }, "client: ${bridgeSockets.connects}")
        // The system can give the port of a closed relay to a bridge.
        val servers = listOfNotNull(host.port, relay.port.takeIf { relay.isOpen })
        assertTrue(bridgeSockets.ports.none { it in servers }, "client: ${bridgeSockets.connects}")
        assertEquals(relay.tunnels.get(), host.connections.get())
    }

    private fun saved(loginId: String): Boolean = logins.logins().any { it.id == loginId }

    private suspend fun refill() {
        if (endpoint.auth == RelayAuth.PrivacyPass) tokens.refillIfLow(endpoint)
    }

    override fun close() {
        relay.close()
        host.close()
        tokenScope.cancel()
        root.deleteRecursively()
    }

    companion object {
        const val ADA = "ada"
        const val STATIC_TOKEN = "own-relay-token-5d1e"
        private const val SITE = "example.org"
        private const val SEED = 7
        private val OTUS = ImageRoute.OtusRelay
        private val OWN = ImageRoute.OwnRelay("https://relay.test")

        /** An address on the test image host. */
        fun image(name: String): String = "https://images.test/$name"

        /** A message to Ada showing the images [names] of the test image host. */
        fun mail(
            id: String,
            vararg names: String,
            read: Boolean = false,
        ): TestMail = TestMail(id, images = names.map(::image), read = read)
    }
}
