package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KtorRelayHealthTest {
    private val requests = mutableListOf<HttpRequestData>()

    /** A health check whose server gives [answer], on the test's clock so its timeout is the test's. */
    private fun TestScope.health(answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        KtorRelayHealth(
            HttpClient(
                MockEngine.create {
                    dispatcher = StandardTestDispatcher(testScheduler)
                    addHandler { request ->
                        requests += request
                        answer(request)
                    }
                },
            ),
        )

    @Test
    fun aRelayThatSaysOkIsReachable() =
        runTest {
            val result = health { respond("ok\n") }.check("https://relay.example.org:8443")
            assertEquals(RelayHealthResult.Reachable, result)
            val request = requests.single()
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("https://relay.example.org:8443/healthz", request.url.toString())
        }

    @Test
    fun theRequestCarriesNoCredentialsOrCookies() =
        runTest {
            health { respond("ok", headers = headersOf(HttpHeaders.SetCookie, "seen=1")) }
                .also { it.check("https://relay.example.org") }
                .check("https://relay.example.org")
            assertEquals(2, requests.size)
            requests.forEach { request ->
                assertNull(request.headers[HttpHeaders.Authorization])
                assertNull(request.headers[HttpHeaders.ProxyAuthorization])
                assertNull(request.headers[HttpHeaders.Cookie])
            }
        }

    @Test
    fun anotherAnswerIsNotARelay() =
        runTest {
            val answers =
                listOf<suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData>(
                    { respond("<html>Welcome</html>") },
                    { respond("ok", HttpStatusCode.NotFound) },
                    { respond("ok", HttpStatusCode.NoContent) },
                    { respond("okay, this server is up and running") },
                    { respond("") },
                )
            answers.forEach { assertEquals(RelayHealthResult.NotARelay, health(it).check("https://relay.example.org")) }
        }

    @Test
    fun aRedirectIsNotFollowed() =
        runTest {
            val elsewhere = headersOf(HttpHeaders.Location, "https://other.example.net/healthz")
            val result = health { respond("", HttpStatusCode.Found, elsewhere) }.check("https://relay.example.org")
            assertEquals(RelayHealthResult.NotARelay, result)
            assertEquals(listOf("relay.example.org"), requests.map { it.url.host })
        }

    @Test
    fun aServerThatCannotBeReachedIsUnreachable() =
        runTest {
            val result = health { throw IOException("connection refused") }.check("https://relay.example.org")
            assertEquals(RelayHealthResult.Unreachable, result)
        }

    @Test
    fun aServerThatNeverAnswersIsGivenUpOn() =
        runTest {
            assertEquals(
                RelayHealthResult.Unreachable,
                health { awaitCancellation() }.check("https://relay.example.org"),
            )
        }

    @Test
    fun anAddressThatIsNoRelayOriginGetsNoRequest() =
        runTest {
            val health = health { respond("ok") }
            listOf("http://relay.example.org", "https://relay.example.org/path", "").forEach {
                assertEquals(RelayHealthResult.Unreachable, health.check(it), it)
            }
            assertEquals(emptyList(), requests)
        }
}
