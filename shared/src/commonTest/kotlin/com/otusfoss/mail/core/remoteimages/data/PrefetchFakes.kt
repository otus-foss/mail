package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.NetworkCost
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import com.otusfoss.mail.core.remoteimages.domain.MessageImageFetcher
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PrefetchFactsStore
import com.otusfoss.mail.core.remoteimages.domain.PrefetchJob
import com.otusfoss.mail.core.remoteimages.domain.PrefetchQueueStore
import com.otusfoss.mail.core.remoteimages.domain.PrefetchStateStore
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageCache
import com.otusfoss.mail.core.remoteimages.domain.remoteImageUrls
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import kotlinx.coroutines.CoroutineScope
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Instant

/** When the tests' relay route was turned on. */
internal val RELAY_ON: Instant = Instant.parse("2026-11-01T10:00:00Z")

/** The size of every image the tests' fetcher gets. */
internal const val TEST_IMAGE_BYTES = 1000

/** A clock the test moves by hand. */
internal class TestClock(
    var now: Instant = RELAY_ON,
) : Clock {
    override fun now(): Instant = now
}

internal class TestNetwork(
    override var metered: Boolean = false,
    override var dataSaver: Boolean = false,
) : NetworkCost

/** Records each message's fetch and answers each address with [answer]; [during] runs mid-fetch. */
internal class RecordingFetcher(
    var answer: (
        String,
    ) -> ImageFetch = { ImageFetch.Fetched(CachedImage(ByteArray(TEST_IMAGE_BYTES), ImageType.Png)) },
    var during: suspend () -> Unit = {},
) : MessageImageFetcher {
    val calls = mutableListOf<List<String>>()

    override suspend fun fetchAll(
        loginId: String,
        urls: List<String>,
        messageBytes: Long,
    ): Map<String, ImageFetch> {
        calls += urls
        during()
        return urls.associateWith(answer)
    }
}

/** Images by login and address; a forgotten login refuses writes, as the real cache does. */
internal class TestImageCache : RemoteImageCache {
    val images = mutableMapOf<Pair<String, String>, CachedImage>()
    val forgotten = mutableSetOf<String>()

    override suspend fun read(
        loginId: String,
        url: String,
    ): CachedImage? = images[loginId to url]

    override suspend fun contains(
        loginId: String,
        url: String,
    ): Boolean = (loginId to url) in images

    override suspend fun write(
        loginId: String,
        url: String,
        image: CachedImage,
    ): Boolean {
        if (loginId in forgotten) return false
        images[loginId to url] = image
        return true
    }

    override suspend fun forget(loginId: String): Boolean {
        forgotten += loginId
        images.keys.removeAll { it.first == loginId }
        return true
    }
}

/**
 * A prefetcher for Ada against [server], with its fakes in reach. Runs started by a finished sync
 * go in [scope]. The rule allows everyone, and the route uses the Otus relay, until a test changes
 * [behavior].
 */
internal class PrefetchHarness(
    val server: PrefetchServer,
    scope: CoroutineScope,
) {
    val logins = adaLogins()
    val clock = TestClock()
    val network = TestNetwork()
    val fetcher = RecordingFetcher()
    val cache = TestImageCache()
    val woken = mutableListOf<Instant?>()
    var refills = 0
    var behavior = ReadBehavior(remoteImages = RemoteImages.Always, imageRoute = ImageRoute.OtusRelay)
    var known: Set<EmailAddressKey>? = emptySet()
    val jobStore = DeviceStore(InMemoryStringMapStore(), PrefetchQueueStore)
    val stateStore = DeviceStore(InMemoryStringMapStore(), PrefetchStateStore)
    val factStore = DeviceStore(InMemoryStringMapStore(), PrefetchFactsStore)
    private val connections = adaConnections(store = logins, api = server::answer)
    val queue = PrefetchQueue(jobStore, stateStore, { logins.logins().map { it.id }.toSet() }, EmptyCoroutineContext)
    val facts = RelayFacts(factStore, EmptyCoroutineContext)
    val downloads = ImageDownloads(fetcher, cache, facts, network, clock)
    private val discovery =
        JmapImageDiscovery(connections, Mailboxes(InMemoryMailCache()), { SERVER_SITE }, { known }, ::remoteImageUrls)
    val prefetcher =
        ImagePrefetcher(
            queue,
            facts,
            discovery,
            downloads,
            { connections.savedLogins() },
            PrefetchEnvironment({ behavior }, network, { woken += it }, clock, Random(SEED)) { refills++ },
            scope,
        )
    val images = QueuedMessageImages(queue, downloads, { behavior }, clock)

    val jobs: Map<MessageKey, PrefetchJob> get() = jobStore.read()

    /** The first run, which only records when the route went on and where each login's mail stands. */
    suspend fun start() {
        prefetcher.run()
    }

    /** Moves the clock past every job's jitter and runs. */
    suspend fun runLater() {
        clock.now = jobs.values.maxOfOrNull { it.due }?.let { maxOf(it, clock.now) } ?: clock.now
        prefetcher.run()
    }

    companion object {
        const val SERVER_SITE = "example.org"
        const val SEED = 7
    }
}
