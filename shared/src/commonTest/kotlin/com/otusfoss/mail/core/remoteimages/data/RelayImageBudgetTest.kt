package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.relay.domain.TunnelFailure
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.png
import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.ImageBudget
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.MAX_IMAGE_BYTES
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGES
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class RelayImageBudgetTest {
    private val url = "https://img.example.com/a.png"

    @Test
    fun refusesADeclaredLengthOverTheCapBeforeReading() =
        realTimeTest {
            val relay =
                FakeRelayTransport { _, _ ->
                    respond(
                        png(4, 4),
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentLength, "${MAX_IMAGE_BYTES + 1}"),
                    )
                }
            assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", url).failure())
        }

    @Test
    fun capsABodyThatOutgrowsItsDeclaredLength() =
        realTimeTest {
            val body = png(4, 4, padding = 2_000)
            val relay =
                FakeRelayTransport {
                    _,
                    _,
                    ->
                    respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, "100"))
                }
            val fetched = fetcher(relay).fetch("l", url, ImageBudget(maxBytes = 1_000))
            assertEquals(FetchFailure.Refused, fetched.failure())
            assertIs<ImageFetch.Fetched>(fetcher(relay).fetch("l", url, ImageBudget(maxBytes = body.size.toLong())))
        }

    @Test
    fun capsAnEndlessBodyWithoutLengthWhileItStreams() =
        realTimeTest {
            val relay =
                FakeRelayTransport { _, _ ->
                    val endless =
                        CoroutineScope(Dispatchers.Default).writer {
                            channel.writeFully(png(4, 4))
                            while (true) channel.writeFully(ByteArray(64 * 1024))
                        }
                    respond(endless.channel, HttpStatusCode.OK)
                }
            assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", url).failure())
        }

    @Test
    fun acceptsAnImageExactlyAtTheCap() =
        realTimeTest {
            val body = png(4, 4, padding = 500)
            val relay = FakeRelayTransport { _, _ -> respond(ByteReadChannel(body), HttpStatusCode.OK) }
            assertIs<ImageFetch.Fetched>(fetcher(relay).fetch("l", url, ImageBudget(maxBytes = body.size.toLong())))
            val tight = fetcher(relay).fetch("l", url, ImageBudget(maxBytes = body.size - 1L))
            assertEquals(FetchFailure.Refused, tight.failure())
        }

    @Test
    fun sharesTheMessageBudgetAcrossItsImagesInTheGivenOrder() =
        realTimeTest {
            val three = png(4, 4, padding = 3_000_000)
            val relay = FakeRelayTransport { _, _ -> respond(three, HttpStatusCode.OK) }
            val urls = listOf("https://a.example.com/1", "https://b.example.com/2", "https://c.example.com/3")
            val results = fetcher(relay).fetchAll("login-1", urls)
            assertEquals(urls, results.keys.toList())
            assertIs<ImageFetch.Fetched>(results.getValue(urls[0]))
            assertIs<ImageFetch.Fetched>(results.getValue(urls[1]))
            assertEquals(FetchFailure.Refused, results.getValue(urls[2]).failure())
            assertEquals(listOf("login-1"), relay.logins)
        }

    @Test
    fun countsBytesOfRefusedImagesAgainstTheMessage() =
        realTimeTest {
            val big = png(100_000, 100_000, padding = 4_200_000)
            val relay =
                FakeRelayTransport { request, _ ->
                    respond(
                        ByteReadChannel(
                            if (request.url.host ==
                                "big.example.com"
                            ) {
                                big
                            } else {
                                png(4, 4)
                            },
                        ),
                        HttpStatusCode.OK,
                    )
                }
            val urls = listOf("https://big.example.com/1", "https://big.example.com/2", "https://small.example.com/3")
            val results = fetcher(relay).fetchAll("l", urls)
            assertEquals(
                listOf(FetchFailure.Refused, FetchFailure.Refused, FetchFailure.Refused),
                results.values.map {
                    it.failure()
                },
            )
            assertEquals(2, relay.requests.size)
        }

    @Test
    fun fetchesAtMostTheImageLimitOfDistinctAddresses() =
        realTimeTest {
            val relay = FakeRelayTransport { _, _ -> respond(png(1, 1), HttpStatusCode.OK) }
            val urls = (1..40).map { "https://img.example.com/$it.png" }
            val results = fetcher(relay).fetchAll("l", urls + urls.take(5))
            assertEquals(urls, results.keys.toList())
            assertEquals(MAX_MESSAGE_IMAGES, results.values.count { it is ImageFetch.Fetched })
            assertTrue(results.values.drop(MAX_MESSAGE_IMAGES).all { it.failure() == FetchFailure.Refused })
            assertEquals(MAX_MESSAGE_IMAGES, relay.requests.size)
        }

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
                val relay =
                    FakeRelayTransport { _, fake ->
                        fake.tunnelFailure = tunnel
                        throw IOException("tunnel closed")
                    }
                assertEquals(failure, fetcher(relay).fetch("l", url).failure(), tunnel.toString())
            }
        }

    @Test
    fun stopsAMessageOnceTheRelayFails() =
        realTimeTest {
            val relay =
                FakeRelayTransport { _, fake ->
                    fake.tunnelFailure = TunnelFailure.Unauthorized
                    throw IOException("407")
                }
            val urls = listOf("https://a.example.com/1", "https://b.example.com/2", "https://c.example.com/3")
            val results = fetcher(relay).fetchAll("l", urls)
            assertTrue(results.values.all { it.failure() == FetchFailure.RelayUnavailable })
            assertEquals(1, relay.requests.size)
        }

    @Test
    fun neverFetchesWithoutARelay() =
        realTimeTest {
            val relay = FakeRelayTransport { _, _ -> respond(png(1, 1), HttpStatusCode.OK) }
            assertEquals(FetchFailure.RelayUnavailable, fetcher(relay, endpoint = null).fetch("l", url).failure())
            relay.sessionFails = true
            val results = fetcher(relay).fetchAll("l", listOf(url, "http://plain.example.com/x.png"))
            assertEquals(
                listOf(FetchFailure.RelayUnavailable, FetchFailure.Refused),
                results.values.map { it.failure() },
            )
            assertTrue(relay.requests.isEmpty())
        }

    @Test
    fun givesUpOnAHostThatNeverAnswers() =
        realTimeTest {
            val relay = FakeRelayTransport { _, _ -> awaitCancellation() }
            val fetcher = RelayImageFetcher(relay, { RELAY }, timeout = 200.milliseconds)
            assertEquals(FetchFailure.Transient, fetcher.fetch("l", url).failure())
        }
}
