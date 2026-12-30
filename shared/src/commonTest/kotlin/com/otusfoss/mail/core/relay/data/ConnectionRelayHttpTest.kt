package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.ContinuationInterceptor
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ConnectionRelayHttpTest {
    private val endpoint = RelayEndpoint("relay.example", auth = RelayAuth.PrivacyPass)

    private suspend fun exchange(
        answer: String,
        request: RelayRequest = RelayRequest("GET", "/healthz"),
        maxBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
    ): Pair<RelayResponse, ScriptedConnector> {
        val connector = ScriptedConnector(answer)
        return ConnectionRelayHttp(connector).exchange(endpoint, request, maxBytes) to connector
    }

    private suspend fun refused(
        answer: String,
        maxBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
    ) = assertFailsWith<RelayUnreachable> { exchange(answer, maxBytes = maxBytes) }

    @Test
    fun writesOneClosingRequestAndReadsAContentLengthBody() =
        runTest {
            val request =
                RelayRequest("POST", "/v1/token-batch", listOf("Content-Type" to "application/x"), byteArrayOf(1, 2, 3))
            val (response, connector) =
                exchange(
                    "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 2\r\n\r\nok",
                    request,
                )

            assertEquals(200, response.status)
            assertEquals("text/plain", response.header("content-type"))
            assertEquals("ok", response.body.decodeToString())
            val connection = connector.opened.single()
            assertEquals(
                "POST /v1/token-batch HTTP/1.1\r\nHost: relay.example\r\nContent-Type: application/x\r\n" +
                    "Content-Length: 3\r\nConnection: close\r\n\r\n\u0001\u0002\u0003",
                connection.written,
            )
            assertTrue(connection.closed)
        }

    @Test
    fun readsChunkedAndCloseDelimitedBodies() =
        runTest {
            val chunks = "5;ext=1\r\nhello\r\n6\r\n world\r\n0\r\nX-Trailer: 1\r\n\r\n"
            val chunked = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n$chunks"
            assertEquals("hello world", exchange(chunked).first.body.decodeToString())
            assertEquals("to the end", exchange("HTTP/1.1 503 Busy\r\n\r\nto the end").first.body.decodeToString())
            assertContentEquals(ByteArray(0), exchange("HTTP/1.1 204 No Content\r\n\r\n").first.body)
        }

    @Test
    fun namesTheRelaysPortInHostUnlessItIs443() =
        runTest {
            val connector = ScriptedConnector("HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n")
            ConnectionRelayHttp(connector).exchange(endpoint.copy(port = 8443), RelayRequest("GET", "/healthz"))
            assertTrue("Host: relay.example:8443\r\n" in connector.opened.single().written)
        }

    @Test
    fun aGetWithoutBodyHasNoContentLengthAndIpv6HostsAreBracketed() =
        runTest {
            val connector = ScriptedConnector("HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n")
            ConnectionRelayHttp(
                connector,
            ).exchange(endpoint.copy(host = "2001:db8::1"), RelayRequest("GET", "/healthz"))

            assertEquals(
                "GET /healthz HTTP/1.1\r\nHost: [2001:db8::1]\r\nConnection: close\r\n\r\n",
                connector.opened.single().written,
            )
        }

    @Test
    fun refusesARelayHostThatCouldSplitTheHead() =
        runTest {
            listOf("relay.example\r\nEvil: 1", "relay example", "").forEach { host ->
                assertFailsWith<IllegalArgumentException> {
                    ConnectionRelayHttp(
                        ScriptedConnector("HTTP/1.1 200 OK\r\n\r\n"),
                    ).exchange(endpoint.copy(host = host), RelayRequest("GET", "/"))
                }
            }
        }

    @Test
    fun countsChunkLinesAndTrailersAgainstTheLimit() =
        runTest {
            val extension = ";x=" + "y".repeat(500)
            val chunks = (1..4).joinToString("") { "1$extension\r\na\r\n" } + "0\r\n\r\n"
            refused("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n$chunks", maxBytes = 1_000)
            val trailers = "0\r\n" + "X-T: ${"z".repeat(300)}\r\n".repeat(4) + "\r\n"
            refused("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n$trailers", maxBytes = 1_000)
        }

    @Test
    fun refusesAnswersOverTheSizeLimit() =
        runTest {
            refused("HTTP/1.1 200 OK\r\nContent-Length: 2000\r\n\r\n" + "x".repeat(2000), maxBytes = 1000)
            refused("HTTP/1.1 200 OK\r\n\r\n" + "x".repeat(2000), maxBytes = 1000)
            refused(
                "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n7d0\r\n" + "x".repeat(2000) + "\r\n0\r\n\r\n",
                maxBytes = 1000,
            )
            refused(
                "HTTP/1.1 200 OK\r\nX-Big: " + "x".repeat(20_000) + "\r\nContent-Length: 0\r\n\r\n",
                maxBytes =
                    1 shl 20,
            )
            refused("HTTP/1.1 200 OK\r\nContent-Length: 99999999999\r\n\r\n")
        }

    @Test
    fun refusesMalformedAnswers() =
        runTest {
            listOf(
                "",
                "HTTP/1.0 200 OK\r\nContent-Length: 0\r\n\r\n",
                "HTTP/2 200\r\n\r\n",
                "HTTP/1.1 2x0 OK\r\nContent-Length: 0\r\n\r\n",
                "HTTP/1.1 100 Continue\r\n\r\n",
                "HTTP/1.1 200 OK\nContent-Length: 0\n\n",
                "HTTP/1.1 200 OK\r\nContent-Length: 0\r\r\n\r\n",
                "HTTP/1.1 200 OK\r\nNo colon here\r\n\r\n",
                "HTTP/1.1 200 OK\r\nBad Name: x\r\n\r\n",
                "HTTP/1.1 200 OK\r\nX-A: 1\r\n folded\r\n\r\n",
                "HTTP/1.1 200 OK\r\nX-A: \u0000\r\n\r\n",
                "HTTP/1.1 200 OK\r\nX-A: café\r\n\r\n",
                "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nContent-Length: 3\r\n\r\nabc",
                "HTTP/1.1 200 OK\r\nContent-Length: -1\r\n\r\n",
                "HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r\nabc",
                "HTTP/1.1 200 OK\r\nTransfer-Encoding: gzip, chunked\r\n\r\n0\r\n\r\n",
                "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\nContent-Length: 1\r\n\r\n0\r\n\r\n",
                "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\nzz\r\n",
                "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n3\r\nabcd\r\n0\r\n\r\n",
                "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n3\r\nabc\r\n",
                "HTTP/1.1 200 OK\r\nContent-Length: 0\r\n",
            ).forEach { answer -> refused(answer) }
        }

    @Test
    fun acceptsRepeatedEqualContentLengths() =
        runTest {
            assertEquals(
                "ab",
                exchange("HTTP/1.1 200 OK\r\nContent-Length: 2, 2\r\n\r\nab").first.body.decodeToString(),
            )
        }

    @Test
    fun refusesRequestsThatCouldSplitTheHead() =
        runTest {
            listOf(
                RelayRequest("GET", "/x y"),
                RelayRequest("GET", "/x\r\nEvil: 1"),
                RelayRequest("get", "/x"),
                RelayRequest("GET", "x"),
                RelayRequest("GET", "/x", listOf("X-A" to "1\r\nEvil: 1")),
                RelayRequest("GET", "/x", listOf("Bad Name" to "1")),
                RelayRequest("GET", "/x", listOf("Content-Length" to "1")),
                RelayRequest("GET", "/x", listOf("Host" to "elsewhere")),
            ).forEach { request ->
                assertFailsWith<IllegalArgumentException> { exchange("HTTP/1.1 200 OK\r\n\r\n", request) }
            }
        }

    @Test
    fun anUnreachableRelayFailsTheExchange() =
        runTest {
            assertFailsWith<RelayUnreachable> {
                ConnectionRelayHttp(ScriptedConnector()).exchange(endpoint, RelayRequest("GET", "/"))
            }
        }

    @Test
    fun connectsReadsAndClosesOnItsOwnDispatcherWhateverTheCaller() =
        runTest {
            val io = StandardTestDispatcher(testScheduler)
            var connectedOn: ContinuationInterceptor? = null
            val scripted = ScriptedConnector("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok")
            val connector =
                object : RelayConnector {
                    override suspend fun connect(endpoint: RelayEndpoint): RelayConnection {
                        connectedOn = currentCoroutineContext()[ContinuationInterceptor]
                        return scripted.connect(endpoint)
                    }
                }

            val response =
                ConnectionRelayHttp(
                    connector,
                    dispatcher = io,
                ).exchange(endpoint, RelayRequest("GET", "/healthz"))

            assertEquals("ok", response.body.decodeToString())
            assertEquals(io, connectedOn)
            assertTrue(scripted.opened.single().closed)
        }

    @Test
    fun anInterimAnswerIsSkipped() =
        runTest {
            val answer = "HTTP/1.1 100 Continue\r\n\r\nHTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok"
            val response = exchange(answer).first
            assertEquals(200, response.status)
            assertEquals("ok", response.body.decodeToString())
        }
}
