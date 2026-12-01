package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

class RelayHttpHealthTest {
    private val endpoints = mutableListOf<RelayEndpoint>()

    /** A health check over one scripted connection per answer. */
    private fun health(vararg answers: String): Pair<RelayHttpHealth, ScriptedConnector> {
        val connector = ScriptedConnector(*answers)
        val recording =
            RelayConnector { endpoint ->
                endpoints += endpoint
                connector.connect(endpoint)
            }
        return RelayHttpHealth(ConnectionRelayHttp(recording, dispatcher = Dispatchers.Unconfined)) to connector
    }

    private suspend fun result(answer: String) = health(answer).first.check("https://relay.example.org")

    private fun ok(body: String) = "HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\n\r\n$body"

    @Test
    fun aRelayThatSaysOkIsReachable() =
        runTest {
            val (health, connector) = health(ok("ok\n"))
            assertEquals(RelayHealthResult.Reachable, health.check("https://relay.example.org:8443"))
            assertEquals(listOf(RelayEndpoint("relay.example.org", 8443, RelayAuth.None)), endpoints)
            assertTrue(
                connector.opened
                    .single()
                    .written
                    .startsWith("GET /healthz HTTP/1.1\r\n"),
            )
            assertTrue(connector.opened.single().closed)
        }

    @Test
    fun theRequestCarriesNoCredentialsOrCookiesEvenAfterTheRelaySetOne() =
        runTest {
            val cookie = "HTTP/1.1 200 OK\r\nSet-Cookie: seen=1\r\nContent-Length: 2\r\n\r\nok"
            val (health, connector) = health(cookie, cookie)
            health.check("https://relay.example.org")
            health.check("https://relay.example.org")
            // Each test is a connection of its own, and nothing of the first reaches the second.
            assertEquals(2, connector.opened.size)
            connector.opened.map { it.written.lowercase() }.forEach { request ->
                assertFalse("cookie" in request, request)
                assertFalse("authorization" in request, request)
            }
        }

    @Test
    fun anotherAnswerIsNotARelay() =
        runTest {
            val page = "<html>Welcome</html>"
            val answers =
                listOf(
                    ok(page),
                    "HTTP/1.1 404 Not Found\r\nContent-Length: 2\r\n\r\nok",
                    "HTTP/1.1 204 No Content\r\n\r\n",
                    ok("ok".padEnd(17)),
                    ok("okay"),
                    ok(""),
                )
            answers.forEach { assertEquals(RelayHealthResult.NotARelay, result(it), it) }
            assertEquals(RelayHealthResult.Reachable, result(ok("ok".padEnd(16))))
        }

    @Test
    fun aRedirectIsNotFollowed() =
        runTest {
            val (health, connector) =
                health("HTTP/1.1 302 Found\r\nLocation: https://other.example.net/healthz\r\nContent-Length: 0\r\n\r\n")
            assertEquals(RelayHealthResult.NotARelay, health.check("https://relay.example.org"))
            assertEquals(1, connector.opened.size)
            assertEquals(listOf("relay.example.org"), endpoints.map { it.host })
        }

    @Test
    fun aRelayThatCannotBeReachedOrBreaksTheProtocolIsUnreachable() =
        runTest {
            assertEquals(RelayHealthResult.Unreachable, health().first.check("https://relay.example.org"))
            assertEquals(RelayHealthResult.Unreachable, result("SSH-2.0-OpenSSH\r\n"))
            assertEquals(RelayHealthResult.Unreachable, result(ok("x".repeat(70_000))))
        }

    @Test
    fun whateverTheTransportThrowsIsUnreachable() =
        runTest {
            listOf(
                IllegalStateException("tls"),
                IllegalArgumentException("host"),
                UnsupportedOperationException(),
            ).forEach {
                val health = RelayHttpHealth(answering { throw it })
                assertEquals(RelayHealthResult.Unreachable, health.check("https://relay.example.org"))
            }
        }

    @Test
    fun aRelayThatNeverAnswersIsGivenUpOn() =
        runTest {
            val health = RelayHttpHealth(answering { awaitCancellation() })
            assertEquals(RelayHealthResult.Unreachable, health.check("https://relay.example.org"))
        }

    @Test
    fun aCancelledTestStaysCancelled() =
        runTest {
            val waiting = RelayHttpHealth(answering { awaitCancellation() }, timeout = 1.hours)
            val check = async { waiting.check("https://relay.example.org") }
            testScheduler.runCurrent()
            check.cancelAndJoin()
            assertTrue(check.isCancelled)
            val stopped = RelayHttpHealth(answering { throw CancellationException("stop") })
            assertFailsWith<CancellationException> { stopped.check("https://relay.example.org") }
        }

    @Test
    fun anAddressThatIsNoRelayOriginGetsNoRequest() =
        runTest {
            val (health, connector) = health(ok("ok"))
            listOf("http://relay.example.org", "https://relay.example.org/path", "").forEach {
                assertEquals(RelayHealthResult.Unreachable, health.check(it), it)
            }
            assertEquals(emptyList(), connector.opened)
        }

    private fun answering(answer: suspend () -> RelayResponse) =
        object : RelayHttp {
            override suspend fun exchange(
                endpoint: RelayEndpoint,
                request: RelayRequest,
                maxResponseBytes: Int,
            ): RelayResponse = answer()
        }
}
