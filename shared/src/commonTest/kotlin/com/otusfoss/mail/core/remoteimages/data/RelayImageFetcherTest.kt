package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.remoteimages.data.ImageFixtures.png
import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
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
    private val url = "https://img.example.com/a.png"

    @Test
    fun fetchesAnImageThroughOneSessionForTheLogin() =
        realTimeTest {
            val relay = FakeRelayTransport { pngAnswer() }
            val image = assertIs<ImageFetch.Fetched>(fetcher(relay).fetch("login-1", url)).image
            assertEquals(ImageType.Png, image.type)
            assertTrue(png(10, 10).contentEquals(image.bytes))
            assertEquals(listOf("login-1"), relay.logins)
            assertEquals(listOf("img.example.com"), relay.allowed)
            assertEquals(listOf(url), relay.requests.map { it.url.toString() })
        }

    @Test
    fun sendsOnlyTheFixedHeadersOnEveryHop() =
        realTimeTest {
            val relay =
                FakeRelayTransport { request ->
                    if (request.url.encodedPath == "/a.png") redirect("https://cdn.example.net/b.png") else pngAnswer()
                }
            assertIs<ImageFetch.Fetched>(fetcher(relay).fetch("login-1", url))
            assertEquals(2, relay.requests.size)
            relay.requests.forEach { request ->
                assertEquals("GET", request.method.value)
                assertEquals(listOf("Mozilla/5.0"), request.headers.getAll(HttpHeaders.UserAgent))
                assertEquals(
                    listOf("image/avif,image/webp,image/png,image/jpeg,image/gif"),
                    request.headers.getAll(HttpHeaders.Accept),
                )
                assertEquals(listOf("en"), request.headers.getAll(HttpHeaders.AcceptLanguage))
                assertEquals(listOf("identity"), request.headers.getAll(HttpHeaders.AcceptEncoding))
                assertEquals(
                    EXPECTED_HEADERS,
                    request.headers
                        .names()
                        .map { it.lowercase() }
                        .toSet(),
                )
            }
        }

    @Test
    fun ignoresSetCookieOnLaterHopsAndFetches() =
        realTimeTest {
            val cookie = Headers.build { append(HttpHeaders.SetCookie, "track=1; Domain=example.com; Path=/") }
            val relay =
                FakeRelayTransport { request ->
                    when (request.url.encodedPath) {
                        "/a.png" -> respond("", HttpStatusCode.Found, cookie + (HttpHeaders.Location to "/b.png"))
                        else -> respond(png(10, 10), HttpStatusCode.OK, cookie)
                    }
                }
            val fetcher = fetcher(relay)
            fetcher.fetch("login-1", url)
            fetcher.fetchAll("login-1", listOf(url, "https://img.example.com/c.png"))
            assertEquals(5, relay.requests.size)
            assertTrue(relay.requests.none { it.headers.contains(HttpHeaders.Cookie) })
            assertTrue(relay.requests.none { it.headers.contains(HttpHeaders.Referrer) })
        }

    @Test
    fun followsAtMostThreeCheckedRedirects() =
        realTimeTest {
            fun chain(hops: Int) =
                FakeRelayTransport { request ->
                    val hop =
                        request.url.encodedPath
                            .removePrefix("/")
                            .toInt()
                    if (hop < hops) redirect("https://h$hop.example.com/${hop + 1}") else pngAnswer()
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
    fun resolvesRelativeRedirectsWithoutDotSegments() =
        realTimeTest {
            val relay =
                FakeRelayTransport { request ->
                    if (request.url.encodedPath ==
                        "/news/a.png"
                    ) {
                        redirect("../img/%F0%9F%98%80/😀.png")
                    } else {
                        pngAnswer()
                    }
                }
            assertIs<ImageFetch.Fetched>(fetcher(relay).fetch("l", "https://img.example.com/news/a.png"))
            assertEquals(
                "/img/%F0%9F%98%80/%F0%9F%98%80.png",
                relay.requests
                    .last()
                    .url.encodedPath,
            )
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
                val relay = FakeRelayTransport { redirect(location, HttpStatusCode.TemporaryRedirect) }
                assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", url).failure(), location)
                assertEquals(1, relay.requests.size, location)
                assertEquals(listOf("img.example.com"), relay.allowed, location)
            }
            val withoutLocation = FakeRelayTransport { respond("", HttpStatusCode.Found) }
            assertEquals(FetchFailure.Refused, fetcher(withoutLocation).fetch("l", url).failure())
        }

    @Test
    fun refusesAnAnswerFromAClientThatFollowedARedirectItself() =
        realTimeTest {
            listOf("https://127.0.0.1/b.png", "/other.png").forEach { location ->
                val relay =
                    FakeRelayTransport(followsRedirects = true) { request ->
                        if (request.url.encodedPath == "/a.png") redirect(location) else pngAnswer()
                    }
                assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", url).failure(), location)
            }
        }

    @Test
    fun refusesAddressesBeforeOpeningASession() =
        realTimeTest {
            val relay = FakeRelayTransport { pngAnswer() }
            listOf(
                "http://img.example.com/a.png",
                "https://127.0.0.1/a.png",
                "https://2130706433/a.png",
                "https://localhost/a.png",
                "https://img.example.com:8080/a.png",
                "https://u:p@img.example.com/a.png",
            ).forEach { assertEquals(FetchFailure.Refused, fetcher(relay).fetch("login-1", it).failure(), it) }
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
                val relay = FakeRelayTransport { respond(png(10, 10), status, PNG_TYPE) }
                assertEquals(failure, fetcher(relay).fetch("l", url).failure(), status.toString())
            }
        }

    @Test
    fun trustsTheFirstBytesOverTheServersContentType() =
        realTimeTest {
            val svg = """<svg xmlns="http://www.w3.org/2000/svg" width="1" height="1"/>"""
            listOf(svg, "<html><body>tracking</body></html>").forEach { body ->
                val relay = FakeRelayTransport { respond(body, HttpStatusCode.OK, PNG_TYPE) }
                assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", url).failure())
            }
            val gifType = headersOf(HttpHeaders.ContentType, "image/gif")
            val labelledGif = FakeRelayTransport { respond(png(4, 4), HttpStatusCode.OK, gifType) }
            assertEquals(ImageType.Png, assertIs<ImageFetch.Fetched>(fetcher(labelledGif).fetch("l", url)).image.type)
        }

    @Test
    fun refusesEveryContentCodingButIdentity() =
        realTimeTest {
            val compressed =
                listOf(listOf("gzip"), listOf("identity", "br"), listOf("identity, deflate"), listOf("GZIP"))
            compressed.forEach { codings ->
                val headers = Headers.build { appendAll(HttpHeaders.ContentEncoding, codings) }
                val relay = FakeRelayTransport { respond(png(4, 4), HttpStatusCode.OK, headers) }
                assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", url).failure(), codings.toString())
            }
            val plain = headersOf(HttpHeaders.ContentEncoding, "identity")
            val identity = FakeRelayTransport { respond(png(4, 4), HttpStatusCode.OK, plain) }
            assertIs<ImageFetch.Fetched>(fetcher(identity).fetch("l", url))
        }

    @Test
    fun refusesADimensionBombWithoutDecodingIt() =
        realTimeTest {
            val relay = FakeRelayTransport { respond(png(100_000, 100_000), HttpStatusCode.OK, PNG_TYPE) }
            assertEquals(FetchFailure.Refused, fetcher(relay).fetch("l", url).failure())
        }
}

internal val RELAY = RelayEndpoint("relay.example.net", auth = RelayAuth.None)

internal val PNG_TYPE = headersOf(HttpHeaders.ContentType, "image/png")

private val EXPECTED_HEADERS = setOf("user-agent", "accept", "accept-language", "accept-encoding")

internal fun MockRequestHandleScope.pngAnswer(): HttpResponseData = respond(png(10, 10), HttpStatusCode.OK, PNG_TYPE)

internal fun MockRequestHandleScope.redirect(
    location: String,
    status: HttpStatusCode = HttpStatusCode.Found,
): HttpResponseData = respond("", status, headersOf(HttpHeaders.Location, location))

private operator fun Headers.plus(header: Pair<String, String>): Headers =
    Headers.build {
        appendAll(this@plus)
        append(header.first, header.second)
    }

internal fun fetcher(
    relay: FakeRelayTransport,
    endpoint: RelayEndpoint? = RELAY,
) = RelayImageFetcher(relay, { endpoint })

/** Runs [block] on real threads, so the fetcher's time limits run on the clock the mock engine answers by. */
internal fun realTimeTest(block: suspend CoroutineScope.() -> Unit): TestResult =
    runTest { withContext(Dispatchers.Default, block) }

internal fun ImageFetch?.failure(): FetchFailure? = (this as? ImageFetch.Failed)?.failure
