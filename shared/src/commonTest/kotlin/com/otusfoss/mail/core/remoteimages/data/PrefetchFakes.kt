package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.NetworkCost
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.FetchProgress
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import com.otusfoss.mail.core.remoteimages.domain.MessageImageFetcher
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PrefetchFactsStore
import com.otusfoss.mail.core.remoteimages.domain.PrefetchJob
import com.otusfoss.mail.core.remoteimages.domain.PrefetchQueueStore
import com.otusfoss.mail.core.remoteimages.domain.PrefetchStateStore
import com.otusfoss.mail.core.remoteimages.domain.QueuedState
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageCache
import com.otusfoss.mail.core.remoteimages.domain.remoteImageUrls
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.random.Random
import kotlin.test.assertEquals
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

/**
 * Records each message's fetch and answers each address with [answer], telling the progress each
 * image's [TEST_IMAGE_BYTES] and result as it goes; [during] runs after the first image.
 */
internal class RecordingFetcher(
    var answer: (String) -> ImageFetch = { fetched() },
    var during: suspend () -> Unit = {},
) : MessageImageFetcher {
    val calls = mutableListOf<List<String>>()

    override suspend fun fetchAll(
        loginId: String,
        urls: List<String>,
        messageBytes: Long,
        progress: FetchProgress,
    ): Map<String, ImageFetch> {
        calls += urls
        return buildMap {
            urls.forEachIndexed { index, url ->
                val result = answer(url)
                progress.read(TEST_IMAGE_BYTES.toLong())
                progress.finished(url, result)
                put(url, result)
                if (index == 0) during()
            }
        }
    }

    companion object {
        fun fetched(): ImageFetch = ImageFetch.Fetched(CachedImage(ByteArray(TEST_IMAGE_BYTES), ImageType.Png))
    }
}

/** Images by login and address; a forgotten login refuses writes, as the real cache does, and so does a [full] one. */
internal class TestImageCache : RemoteImageCache {
    val images = mutableMapOf<Pair<String, String>, CachedImage>()
    val forgotten = mutableSetOf<String>()

    /** Fails every write, as a full disk would. */
    var full = false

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
        if (loginId in forgotten || full) return false
        images[loginId to url] = image
        return true
    }

    override suspend fun bytes(loginId: String): Long =
        images.filterKeys { it.first == loginId }.values.sumOf { it.bytes.size.toLong() }

    override suspend fun restore(loginId: String) {
        forgotten -= loginId
    }

    override suspend fun forget(loginId: String): Boolean {
        forgotten += loginId
        images.keys.removeAll { it.first == loginId }
        return true
    }

    override suspend fun forgetAllBut(savedLogins: suspend () -> Collection<String>?): Boolean {
        val saved = savedLogins()?.toSet() ?: return true
        images.keys.removeAll { it.first !in saved }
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
    test: TestScope,
) {
    private val dispatcher = StandardTestDispatcher(test.testScheduler)
    private val scope: CoroutineScope = test
    val logins = adaLogins()
    val clock = TestClock()
    val network = TestNetwork()
    val fetcher = RecordingFetcher()
    val cache = TestImageCache()
    val woken = mutableListOf<Instant?>()
    var refills = 0
    var behavior = ReadBehavior(remoteImages = RemoteImages.Always, imageRoute = ImageRoute.OtusRelay)
    var known: Set<EmailAddressKey>? = emptySet()

    /** Makes reading the saved logins throw something unexpected. */
    var brokenLogins = false
    val jobStore = DeviceStore(InMemoryStringMapStore(), PrefetchQueueStore)
    val stateStore = DeviceStore(InMemoryStringMapStore(), PrefetchStateStore)
    val factStore = DeviceStore(InMemoryStringMapStore(), PrefetchFactsStore)
    private val connections =
        JmapConnections(
            JmapClient(stalwartLike(STALWART_SESSION, emptyMap(), server::answer, dispatcher)),
            logins,
            dispatcher,
        )
    val queue = PrefetchQueue(jobStore, stateStore, { logins.logins().map { it.id }.toSet() }, EmptyCoroutineContext)
    val facts = RelayFacts(factStore, EmptyCoroutineContext)
    val downloads = ImageDownloads(fetcher, cache, facts, network, { id -> logins.logins().any { it.id == id } }, clock)
    private val discovery =
        JmapImageDiscovery(connections, Mailboxes(InMemoryMailCache()), { SERVER_SITE }, { known }, ::remoteImageUrls)
    val prefetcher =
        ImagePrefetcher(
            queue,
            facts,
            discovery,
            downloads,
            { if (brokenLogins) error("logins broke") else connections.savedLogins() },
            PrefetchEnvironment({ behavior }, network, { woken += it }, clock, Random(SEED)) { refills++ },
            scope,
        )
    val images = QueuedMessageImages(queue, downloads, { behavior }, clock)

    val jobs: Map<MessageKey, PrefetchJob> get() = jobStore.read()

    /** Ada's job for [emailId]. */
    fun job(emailId: String): PrefetchJob = jobs.getValue(MessageKey("ada", emailId))

    /** Where the single image of Ada's job for [emailId] stands. */
    fun imageOf(emailId: String): QueuedState = job(emailId).images.single().state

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

/** A started harness that has found [mail], none of it due yet. */
internal suspend fun TestScope.queued(vararg mail: TestMail): PrefetchHarness {
    val harness = PrefetchHarness(PrefetchServer(), this)
    harness.start()
    harness.server.deliver(*mail)
    harness.prefetcher.run()
    assertEquals(mail.size, harness.jobs.size)
    return harness
}

/** Reports a finished sync to [harness] and waits for everything it started. */
internal suspend fun TestScope.syncAndWait(harness: PrefetchHarness) {
    harness.prefetcher.syncFinished()
    awaitLaunched()
}

/**
 * Waits for the runs launched in this test's scope, and for those they launch in turn. Joining,
 * not advanceUntilIdle: cache reads decode on Dispatchers.Default, and virtual time does not wait
 * for a coroutine parked there.
 */
internal suspend fun TestScope.awaitLaunched() {
    while (true) {
        val launched =
            coroutineContext.job.children
                .filter { it.isActive }
                .toList()
        if (launched.isEmpty()) return
        launched.joinAll()
    }
}
