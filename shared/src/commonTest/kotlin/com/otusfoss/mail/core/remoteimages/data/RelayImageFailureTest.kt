package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.relay.domain.TunnelFailure
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.png
import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.FetchProgress
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGE_BYTES
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RelayImageFailureTest {
    private val url = "https://img.example.com/a.png"

    @Test
    fun mapsTunnelFailuresOfTheSession() =
        realTimeTest {
            val expected =
                mapOf(
                    TunnelFailure.Unreachable to FetchFailure.RelayUnavailable,
                    TunnelFailure.Unauthorized to FetchFailure.RelayUnavailable,
                    TunnelFailure.Busy to FetchFailure.RelayUnavailable,
                    TunnelFailure.Upstream to FetchFailure.Transient,
                    TunnelFailure.Forbidden to FetchFailure.Refused,
                    null to FetchFailure.Transient,
                )
            expected.forEach { (tunnel, failure) ->
                val relay = FakeRelayTransport(tunnel = { tunnel }) { throw IOException("tunnel closed") }
                assertEquals(failure, fetcher(relay).fetch("l", url).failure(), tunnel.toString())
            }
        }

    @Test
    fun stopsAMessageOnceTheRelayFails() =
        realTimeTest {
            val relay = FakeRelayTransport(tunnel = { TunnelFailure.Unauthorized }) { throw IOException("407") }
            val urls = listOf("https://a.example.com/1", "https://b.example.com/2", "https://c.example.com/3")
            val results = fetcher(relay).fetchAll("l", urls)
            assertTrue(results.values.all { it.failure() == FetchFailure.RelayUnavailable })
            assertEquals(1, relay.requests.size)
        }

    @Test
    fun goesOnAfterOneForbiddenDestination() =
        realTimeTest {
            var tunnel: TunnelFailure? = null
            val relay =
                FakeRelayTransport(tunnel = { tunnel }) { request ->
                    if (request.url.host == "forbidden.example.com") {
                        tunnel = TunnelFailure.Forbidden
                        throw IOException("403 from the relay")
                    }
                    tunnel = null
                    respond(png(4, 4), HttpStatusCode.OK)
                }
            val urls = listOf("https://forbidden.example.com/1", "https://ok.example.com/2", "https://ok.example.com/3")
            val results = fetcher(relay).fetchAll("l", urls)
            assertEquals(FetchFailure.Refused, results.getValue(urls[0]).failure())
            assertIs<ImageFetch.Fetched>(results.getValue(urls[1]))
            assertIs<ImageFetch.Fetched>(results.getValue(urls[2]))
        }

    @Test
    fun neverFetchesWithoutARelay() =
        realTimeTest {
            val relay = FakeRelayTransport { pngAnswer() }
            assertEquals(FetchFailure.RelayUnavailable, fetcher(relay, endpoint = null).fetch("l", url).failure())
            val broken = RelayImageFetcher(relay, { error("settings unreadable") })
            assertEquals(FetchFailure.RelayUnavailable, broken.fetch("l", url).failure())
            relay.sessionFails = true
            val results = fetcher(relay).fetchAll("l", listOf(url, "http://plain.example.com/x.png"))
            assertEquals(
                listOf(FetchFailure.RelayUnavailable, FetchFailure.Refused),
                results.values.map { it.failure() },
            )
            assertTrue(relay.requests.isEmpty())
        }

    @Test
    fun propagatesCancellation() =
        realTimeTest {
            val started = CompletableDeferred<Unit>()
            val relay =
                FakeRelayTransport {
                    started.complete(Unit)
                    awaitCancellation()
                }
            var returned = false
            val fetching =
                launch {
                    fetcher(relay).fetchAll("l", listOf(url))
                    returned = true
                }
            started.await()
            fetching.cancelAndJoin()
            assertFalse(returned)
        }

    @Test
    fun tellsProgressEveryByteReadAndEachImageAsItFinishes() =
        realTimeTest {
            val good = png(4, 4)
            val relay =
                FakeRelayTransport { request ->
                    if (request.url.host ==
                        "bad.example.com"
                    ) {
                        respond(ByteArray(500), HttpStatusCode.OK)
                    } else {
                        respond(good, HttpStatusCode.OK)
                    }
                }
            val heard = mutableListOf<String>()
            var read = 0L
            val progress =
                object : FetchProgress {
                    override fun read(bytes: Long) {
                        read += bytes
                    }

                    override suspend fun finished(
                        url: String,
                        result: ImageFetch,
                    ) {
                        heard += url
                    }
                }
            val urls = listOf("https://bad.example.com/x", url)
            val results = fetcher(relay).fetchAll("l", urls, MAX_MESSAGE_IMAGE_BYTES, progress)
            assertEquals(urls, heard)
            assertEquals(FetchFailure.Refused, results.getValue(urls.first()).failure())
            assertEquals(500L + good.size, read)
        }
}
