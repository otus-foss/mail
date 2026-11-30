package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.png
import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RelayImageFetcherTest {
    @Test
    fun fetchesAnImageThroughOneSessionForTheLogin() =
        realTimeTest {
            val relay = FakeRelayTransport { _, _ -> respond(png(10, 10), HttpStatusCode.OK, PNG_TYPE) }
            val fetched = fetcher(relay).fetch("login-1", "https://img.example.com/a.png")
            val image = assertIs<ImageFetch.Fetched>(fetched).image
            assertEquals(ImageType.Png, image.type)
            assertTrue(png(10, 10).contentEquals(image.bytes))
            assertEquals(listOf("login-1"), relay.logins)
            assertEquals(listOf("img.example.com"), relay.allowed)
            assertEquals(listOf("https://img.example.com/a.png"), relay.requests.map { it.url.toString() })
        }

    @Test
    fun sendsOnlyTheFixedHeadersOnEveryHop() =
        realTimeTest {
            val relay =
                FakeRelayTransport { request, _ ->
                    if (request.url.encodedPath == "/a.png") {
                        respond(
                            "",
                            HttpStatusCode.Found,
                            headersOf(HttpHeaders.Location, "https://cdn.example.net/b.png"),
                        )
                    } else {
                        respond(png(10, 10), HttpStatusCode.OK, PNG_TYPE)
                    }
                }
            assertIs<ImageFetch.Fetched>(fetcher(relay).fetch("login-1", "https://img.example.com/a.png"))
            assertEquals(2, relay.requests.size)
            relay.requests.forEach { request ->
                assertEquals("GET", request.method.value)
                assertEquals("Mozilla/5.0", request.headers[HttpHeaders.UserAgent])
                assertEquals(
                    "image/avif,image/webp,image/png,image/jpeg,image/gif",
                    request.headers[HttpHeaders.Accept],
                )
                assertEquals("en", request.headers[HttpHeaders.AcceptLanguage])
                assertEquals("identity", request.headers[HttpHeaders.AcceptEncoding])
                assertEquals(
                    EXPECTED_HEADERS,
                    request.headers
                        .names()
                        .map { it.lowercase() }
                        .toSet(),
                )
                assertEquals(null, request.headers[HttpHeaders.Cookie])
                assertEquals(null, request.headers[HttpHeaders.Referrer])
            }
        }

    @Test
    fun ignoresSetCookieOnLaterHopsAndFetches() =
        realTimeTest {
            val relay =
                FakeRelayTransport { request, _ ->
                    val cookie = headersOf(HttpHeaders.SetCookie, "track=1; Domain=example.com; Path=/")
                    when (request.url.encodedPath) {
                        "/a.png" -> {
                            respond(
                                "",
                                HttpStatusCode.Found,
                                headersOf(
                                    HttpHeaders.Location to listOf("/b.png"),
                                    HttpHeaders.SetCookie to listOf("track=1; Path=/"),
                                ),
                            )
                        }

                        else -> {
                            respond(png(10, 10), HttpStatusCode.OK, cookie)
                        }
                    }
                }
            val fetcher = fetcher(relay)
            fetcher.fetch("login-1", "https://img.example.com/a.png")
            fetcher.fetchAll("login-1", listOf("https://img.example.com/a.png", "https://img.example.com/c.png"))
            assertEquals(5, relay.requests.size)
            assertTrue(relay.requests.none { it.headers.contains(HttpHeaders.Cookie) })
        }

    @Test
    fun followsAtMostThreeCheckedRedirects() =
        realTimeTest {
            fun chain(hops: Int) =
                FakeRelayTransport { request, _ ->
                    val hop =
                        request.url.encodedPath
                            .removePrefix("/")
                            .toInt()
                    if (hop < hops) {
                        respond(
                            "",
                            HttpStatusCode.MovedPermanently,
                            headersOf(HttpHeaders.Location, "https://h$hop.example.com/${hop + 1}"),
                        )
                    } else {
                        respond(png(10, 10), HttpStatusCode.OK, PNG_TYPE)
                    }
                }
            val three = chain(3)
            assertIs<ImageFetch.Fetched>(fetcher(three).fetch("login-1", "https://start.example.com/0"))
            assertEquals(
                listOf("start.example.com", "h0.example.com", "h1.example.com", "h2.example.com"),
                three.allowed,
            )
            assertTrue(three.unallowed.isEmpty())
            val four = chain(4)
            assertEquals(FetchFailure.Refused, fetcher(four).fetch("login-1", "https://start.example.com/0").failure())
            assertEquals(4, four.requests.size)
        }

    @Test
    fun refusesRedirectsThatDowngradeChangePortOrLeaveThePublicInternet() =
        realTimeTest {
            listOf(
                "http://img.example.com/b.png",
                "https://img.example.com:8443/b.png",
                "https://127.0.0.1/b.png",
                "https://[::1]/b.png",
                "https://metadata.internal/b.png",
                "https://user@img.example.com/b.png",
                "file:///etc/passwd",
                "",
            ).forEach { location ->
                val relay =
                    FakeRelayTransport { _, _ ->
                        respond("", HttpStatusCode.TemporaryRedirect, headersOf(HttpHeaders.Location, location))
                    }
                assertEquals(
                    FetchFailure.Refused,
                    fetcher(relay).fetch("l", "https://img.example.com/a.png").failure(),
                    location,
                )
                assertEquals(1, relay.requests.size, location)
                assertEquals(listOf("img.example.com"), relay.allowed, location)
            }
            val withoutLocation = FakeRelayTransport { _, _ -> respond("", HttpStatusCode.Found) }
            assertEquals(
                FetchFailure.Refused,
                fetcher(withoutLocation).fetch("l", "https://img.example.com/a.png").failure(),
            )
        }

    @Test
    fun refusesAnAnswerFromAClientThatFollowedARedirectItself() =
        realTimeTest {
            val relay =
                FakeRelayTransport(followsRedirects = true) { request, _ ->
                    if (request.url.host == "img.example.com") {
                        respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://127.0.0.1/b.png"))
                    } else {
                        respond(png(10, 10), HttpStatusCode.OK, PNG_TYPE)
                    }
                }
            assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", "https://img.example.com/a.png").failure())
        }

    @Test
    fun refusesAddressesBeforeOpeningASession() =
        realTimeTest {
            val relay = FakeRelayTransport { _, _ -> respond(png(10, 10), HttpStatusCode.OK, PNG_TYPE) }
            val fetcher = fetcher(relay)
            listOf(
                "http://img.example.com/a.png",
                "https://127.0.0.1/a.png",
                "https://2130706433/a.png",
                "https://localhost/a.png",
                "https://img.example.com:8080/a.png",
                "https://u:p@img.example.com/a.png",
            ).forEach { assertEquals(FetchFailure.Refused, fetcher.fetch("login-1", it).failure(), it) }
            assertTrue(relay.logins.isEmpty())
            assertTrue(relay.requests.isEmpty())
        }

    @Test
    fun mapsStatusesToRetryOrRefuse() =
        realTimeTest {
            val expected =
                mapOf(
                    HttpStatusCode.TooManyRequests to FetchFailure.Transient,
                    HttpStatusCode.InternalServerError to FetchFailure.Transient,
                    HttpStatusCode.BadGateway to FetchFailure.Transient,
                    HttpStatusCode.ServiceUnavailable to FetchFailure.Transient,
                    HttpStatusCode.NotFound to FetchFailure.Refused,
                    HttpStatusCode.Forbidden to FetchFailure.Refused,
                    HttpStatusCode.Unauthorized to FetchFailure.Refused,
                    HttpStatusCode.Gone to FetchFailure.Refused,
                    HttpStatusCode.NotModified to FetchFailure.Refused,
                    HttpStatusCode.MultipleChoices to FetchFailure.Refused,
                    HttpStatusCode.NoContent to FetchFailure.Refused,
                    HttpStatusCode.PartialContent to FetchFailure.Refused,
                    HttpStatusCode.Accepted to FetchFailure.Refused,
                )
            expected.forEach { (status, failure) ->
                val relay = FakeRelayTransport { _, _ -> respond(png(10, 10), status, PNG_TYPE) }
                assertEquals(
                    failure,
                    fetcher(relay).fetch("l", "https://img.example.com/a.png").failure(),
                    status.toString(),
                )
            }
        }

    @Test
    fun trustsTheFirstBytesOverTheServersContentType() =
        realTimeTest {
            val svg = """<svg xmlns="http://www.w3.org/2000/svg" width="1" height="1"/>"""
            val html = "<html><body>tracking</body></html>"
            listOf(svg, html).forEach { body ->
                val relay = FakeRelayTransport { _, _ -> respond(body, HttpStatusCode.OK, PNG_TYPE) }
                assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", "https://img.example.com/a.png").failure())
            }
            val labelledGif =
                FakeRelayTransport {
                    _,
                    _,
                    ->
                    respond(png(4, 4), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/gif"))
                }
            val image =
                assertIs<ImageFetch.Fetched>(
                    fetcher(labelledGif).fetch("l", "https://img.example.com/a.png"),
                ).image
            assertEquals(ImageType.Png, image.type)
        }

    @Test
    fun refusesCompressedBodies() =
        realTimeTest {
            val relay =
                FakeRelayTransport { _, _ ->
                    respond(png(4, 4), HttpStatusCode.OK, headersOf(HttpHeaders.ContentEncoding, "gzip"))
                }
            assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", "https://img.example.com/a.png").failure())
        }

    @Test
    fun refusesADimensionBombWithoutDecodingIt() =
        realTimeTest {
            val relay = FakeRelayTransport { _, _ -> respond(png(100_000, 100_000), HttpStatusCode.OK, PNG_TYPE) }
            assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", "https://img.example.com/bomb.png").failure())
        }
}

internal val RELAY = RelayEndpoint("relay.example.net", auth = RelayAuth.None)

internal val PNG_TYPE = headersOf(HttpHeaders.ContentType, "image/png")

private val EXPECTED_HEADERS = setOf("user-agent", "accept", "accept-language", "accept-encoding")

internal fun fetcher(
    relay: FakeRelayTransport,
    endpoint: RelayEndpoint? = RELAY,
) = RelayImageFetcher(relay, { endpoint })

/** Runs [block] on real threads, so the fetcher's time limit runs on the clock the mock engine answers by. */
internal fun realTimeTest(block: suspend CoroutineScope.() -> Unit): TestResult =
    runTest { withContext(Dispatchers.Default, block) }

internal fun ImageFetch?.failure(): FetchFailure? = (this as? ImageFetch.Failed)?.failure
