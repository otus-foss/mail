package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.settings.domain.ImageRoute
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals

class QueuedMessageImagesTest {
    private val message = MessageKey("ada", "m1")
    private val url = "https://img.example.com/m1.png"

    @Test
    fun observingShowsQueuedThenCachedWithoutFetching() =
        runTest {
            val harness = queued()
            val seen = mutableListOf<Map<String, ImageState>>()
            backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { harness.images.states(message).toList(seen) }
            yield()
            assertEquals(listOf(mapOf(url to ImageState.Queued)), seen)
            assertEquals(emptyList(), harness.fetcher.calls)
            harness.runLater()
            yield()
            assertEquals(mapOf(url to ImageState.Cached), seen.last())
            assertEquals(1, harness.fetcher.calls.size)
        }

    @Test
    fun aFailedImageShowsAsFailed() =
        runTest {
            val harness = queued()
            harness.fetcher.answer = { ImageFetch.Failed(FetchFailure.Refused) }
            harness.runLater()
            assertEquals(mapOf(url to ImageState.Failed), harness.images.states(message).first())
        }

    @Test
    fun aMessageNeverQueuedHasNoStates() =
        runTest {
            val harness = queued()
            assertEquals(emptyMap(), harness.images.states(MessageKey("ada", "other")).first())
        }

    @Test
    fun loadingNowFetchesAtOnceWithoutWaitingForTheJob() =
        runTest {
            val harness = queued()
            val extra = "https://cdn.example.net/extra.png"
            harness.images.loadNow(message, listOf(url, extra, "http://plain.example/x.png"))
            assertEquals(listOf(listOf(url, extra)), harness.fetcher.calls)
            assertEquals(
                mapOf(url to ImageState.Cached, extra to ImageState.Cached),
                harness.images.states(message).first(),
            )
        }

    @Test
    fun loadingNowOnTheDirectRouteFetchesNothing() =
        runTest {
            val harness = queued()
            harness.behavior = harness.behavior.copy(imageRoute = ImageRoute.Direct)
            harness.images.loadNow(message, listOf(url))
            assertEquals(emptyList(), harness.fetcher.calls)
        }

    @Test
    fun withoutARelayFetcherTheRouteIsUnavailableAndNothingIsFetched() =
        runTest {
            val harness = queued()
            val downloads =
                ImageDownloads(fetcher = null, harness.cache, harness.facts, harness.network, { true }, harness.clock)
            assertEquals(mapOf(url to FetchFailure.RelayUnavailable), downloads.fetch("ada", listOf(url)))
            assertEquals(emptyList(), harness.fetcher.calls)
        }

    @Test
    fun aTransientFailureOfLoadingNowKeepsTheImageQueuedAndARefusalFailsIt() =
        runTest {
            val harness = queued()
            harness.fetcher.answer = { ImageFetch.Failed(FetchFailure.Transient) }
            harness.images.loadNow(message, listOf(url))
            assertEquals(mapOf(url to ImageState.Queued), harness.images.states(message).first())
            harness.fetcher.answer = { ImageFetch.Failed(FetchFailure.Refused) }
            harness.images.loadNow(message, listOf(url))
            assertEquals(mapOf(url to ImageState.Failed), harness.images.states(message).first())
        }

    private suspend fun TestScope.queued(): PrefetchHarness {
        val harness = PrefetchHarness(PrefetchServer(), this)
        harness.start()
        harness.server.deliver(TestMail("m1"))
        harness.prefetcher.run()
        return harness
    }
}
