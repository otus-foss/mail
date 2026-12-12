package com.otusfoss.mail.core.remoteimages.data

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
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class RelayImageBudgetTest {
    private val url = "https://img.example.com/a.png"

    @Test
    fun refusesADeclaredLengthOverTheCapBeforeReading() =
        realTimeTest {
            val tooLong = headersOf(HttpHeaders.ContentLength, "${MAX_IMAGE_BYTES + 1}")
            val relay = FakeRelayTransport { respond(png(4, 4), HttpStatusCode.OK, tooLong) }
            assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", url).failure())
        }

    @Test
    fun capsABodyThatOutgrowsItsDeclaredLengthAndNeverKeepsAMismatch() =
        realTimeTest {
            val body = png(4, 4, padding = 2_000)
            val relay =
                FakeRelayTransport { respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, "100")) }
            assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", url, ImageBudget(maxBytes = 1_000)).failure())
            val withinCap = fetcher(relay).fetch("l", url, ImageBudget(maxBytes = body.size.toLong()))
            assertEquals(FetchFailure.Transient, withinCap.failure())
        }

    @Test
    fun treatsABodyShortOfItsLengthAsTransient() =
        realTimeTest {
            val declared = headersOf(HttpHeaders.ContentLength, "5000")
            val relay =
                FakeRelayTransport { respond(ByteReadChannel(png(4, 4, padding = 100)), HttpStatusCode.OK, declared) }
            assertEquals(FetchFailure.Transient, fetcher(relay).fetch("l", url).failure())
        }

    @Test
    fun capsAnEndlessBodyWithoutLengthWhileItStreams() =
        realTimeTest {
            val endless = ByteChannel()
            val writing =
                launch {
                    endless.writeFully(png(4, 4))
                    while (true) endless.writeFully(ByteArray(64 * 1024))
                }
            val relay = FakeRelayTransport { respond(endless, HttpStatusCode.OK) }
            assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", url).failure())
            writing.cancelAndJoin()
        }

    @Test
    fun treatsAResetMidBodyAsTransientAndStillChargesWhatArrived() =
        realTimeTest {
            val half = png(4, 4, padding = 3_000_000)
            val relay =
                FakeRelayTransport { request ->
                    if (request.url.host == "reset.example.com") {
                        val body = ByteChannel()
                        launch {
                            body.writeFully(half)
                            body.flush()
                            // Lets the reader take what arrived before the connection drops.
                            delay(200)
                            body.cancel(IOException("connection reset"))
                        }
                        respond(body, HttpStatusCode.OK)
                    } else {
                        respond(png(4, 4, padding = 3_000_000), HttpStatusCode.OK)
                    }
                }
            val urls = listOf("https://reset.example.com/1", "https://reset.example.com/2", "https://ok.example.com/3")
            val results = fetcher(relay).fetchAll("l", urls)
            assertEquals(
                listOf(
                    FetchFailure.Transient,
                    FetchFailure.Transient,
                    FetchFailure.Refused,
                ),
                results.values.map {
                    it.failure()
                },
            )
        }

    @Test
    fun acceptsAnImageExactlyAtTheCap() =
        realTimeTest {
            val body = png(4, 4, padding = 500)
            val relay = FakeRelayTransport { respond(ByteReadChannel(body), HttpStatusCode.OK) }
            assertIs<ImageFetch.Fetched>(fetcher(relay).fetch("l", url, ImageBudget(maxBytes = body.size.toLong())))
            val tight = fetcher(relay).fetch("l", url, ImageBudget(maxBytes = body.size - 1L))
            assertEquals(FetchFailure.Refused, tight.failure())
        }

    @Test
    fun clampsAnyBudgetToTheImageLimit() =
        realTimeTest {
            val relay =
                FakeRelayTransport {
                    respond(
                        ByteReadChannel(png(4, 4, padding = MAX_IMAGE_BYTES.toInt())),
                        HttpStatusCode.OK,
                    )
                }
            assertEquals(
                FetchFailure.Refused,
                fetcher(relay).fetch("l", url, ImageBudget(maxBytes = Long.MAX_VALUE)).failure(),
            )
        }

    @Test
    fun sharesTheMessageBudgetAcrossItsImagesInTheGivenOrder() =
        realTimeTest {
            val relay = FakeRelayTransport { respond(png(4, 4, padding = 3_000_000), HttpStatusCode.OK) }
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
            val bomb = png(100_000, 100_000, padding = 4_200_000)
            val relay =
                FakeRelayTransport { request ->
                    respond(
                        ByteReadChannel(
                            if (request.url.host ==
                                "big.example.com"
                            ) {
                                bomb
                            } else {
                                png(4, 4)
                            },
                        ),
                        HttpStatusCode.OK,
                    )
                }
            val urls = listOf("https://big.example.com/1", "https://big.example.com/2", "https://small.example.com/3")
            val results = fetcher(relay).fetchAll("l", urls)
            assertEquals(List(3) { FetchFailure.Refused }, results.values.map { it.failure() })
            assertEquals(2, relay.requests.size)
        }

    @Test
    fun fetchesAtMostTheImageLimitOfDistinctAddresses() =
        realTimeTest {
            val relay = FakeRelayTransport { respond(png(1, 1), HttpStatusCode.OK) }
            val urls = (1..40).map { "https://img${it % 8}.example.com/$it.png" }
            val results = fetcher(relay).fetchAll("l", urls + urls.take(5))
            assertEquals(urls, results.keys.toList())
            assertEquals(MAX_MESSAGE_IMAGES, results.values.count { it is ImageFetch.Fetched })
            assertTrue(results.values.drop(MAX_MESSAGE_IMAGES).all { it.failure() == FetchFailure.Refused })
            assertEquals(MAX_MESSAGE_IMAGES, relay.requests.size)
        }

    @Test
    fun limitsTheHostsAndRequestsOfOneMessage() =
        realTimeTest {
            val manyHosts = FakeRelayTransport { pngAnswer() }
            val hosts = (1..20).map { "https://h$it.example.com/x.png" }
            val byHost = fetcher(manyHosts).fetchAll("l", hosts)
            assertEquals(MAX_MESSAGE_HOSTS, byHost.values.count { it is ImageFetch.Fetched })
            assertEquals(MAX_MESSAGE_HOSTS, manyHosts.allowed.toSet().size)
            val bouncing =
                FakeRelayTransport { request ->
                    val hop = request.url.parameters["hop"]?.toInt() ?: 0
                    if (hop <
                        3
                    ) {
                        redirect("https://img.example.com/x.png?hop=${hop + 1}&n=${request.url.encodedPath}")
                    } else {
                        pngAnswer()
                    }
                }
            val images = (1..32).map { "https://img.example.com/$it.png" }
            val bounced = fetcher(bouncing).fetchAll("l", images)
            assertEquals(MAX_MESSAGE_REQUESTS, bouncing.requests.size)
            assertEquals(MAX_MESSAGE_REQUESTS / 4, bounced.values.count { it is ImageFetch.Fetched })
        }

    @Test
    fun givesUpOnAHostThatNeverAnswers() =
        realTimeTest {
            val relay = FakeRelayTransport { awaitCancellation() }
            val fetcher = RelayImageFetcher(relay, { RELAY }, timeout = 200.milliseconds)
            assertEquals(FetchFailure.Transient, fetcher.fetch("l", url).failure())
        }

    @Test
    fun endsAMessageAtItsDeadline() =
        realTimeTest {
            val relay =
                FakeRelayTransport { request ->
                    if (request.url.host ==
                        "slow.example.com"
                    ) {
                        awaitCancellation()
                    } else {
                        pngAnswer()
                    }
                }
            val fetcher = RelayImageFetcher(relay, { RELAY }, timeout = 10.seconds, messageTimeout = 300.milliseconds)
            val urls = listOf("https://fast.example.com/1", "https://slow.example.com/2", "https://fast.example.com/3")
            val results = fetcher.fetchAll("l", urls)
            assertIs<ImageFetch.Fetched>(results.getValue(urls[0]))
            assertEquals(FetchFailure.Transient, results.getValue(urls[1]).failure())
            assertEquals(FetchFailure.Transient, results.getValue(urls[2]).failure())
        }
}
