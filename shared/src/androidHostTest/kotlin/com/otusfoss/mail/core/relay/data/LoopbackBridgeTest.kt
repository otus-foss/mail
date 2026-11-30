package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.Socket
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Talks to a session's bridge with raw sockets, as another local process could. */
@RunWith(RobolectricTestRunner::class)
class LoopbackBridgeTest {
    private val images = FakeImageHost()
    private val relay = FakeRelay(images.port)
    private val endpoint = RelayEndpoint("127.0.0.1", relay.port, RelayAuth.PrivacyPass)
    private val clients = CapturingClients(OkHttpBridgeClients(TestTls.trust("images")))

    @AfterTest
    fun closeServers() {
        relay.close()
        images.close()
    }

    private fun <T> session(
        limits: BridgeLimits = BridgeLimits(),
        block: suspend (RelaySession, BridgeAddress) -> T,
    ): T =
        runBlocking {
            val tunnels =
                RelayTunnels(CountingCredentials(), TlsRelayConnector(TestTls.trust("relay")), clients, limits)
            tunnels.session(endpoint, "login-1") { session ->
                session.allow("images.test")
                block(session, clients.address)
            }
        }

    private fun local(bridge: BridgeAddress) = Socket(BridgeAddress.HOST, bridge.port)

    private fun Socket.connect(
        target: String = "images.test:443",
        authorization: String?,
    ): String {
        val auth = authorization?.let { "Proxy-Authorization: $it\r\n" }.orEmpty()
        outputStream.write("CONNECT $target HTTP/1.1\r\nHost: $target\r\n$auth\r\n".toByteArray())
        return readHead(inputStream).lineSequence().first()
    }

    @Test
    fun refusesAConnectWithoutTheSecret() {
        val answers =
            session { _, bridge ->
                listOf(null, "Basic b3R1czp3cm9uZw==", bridge.proxyAuthorization + "x").map { authorization ->
                    local(bridge).use { it.connect(authorization = authorization) }
                }
            }

        assertTrue(answers.all { it.startsWith("HTTP/1.1 407 ") }, answers.toString())
        assertTrue(relay.requests.isEmpty())
    }

    @Test
    fun refusesHostsAndPortsTheSessionDidNotAllow() {
        val answers =
            session { _, bridge ->
                listOf("elsewhere.test:443", "images.test:80").map { target ->
                    local(bridge).use { it.connect(target, bridge.proxyAuthorization) }
                }
            }

        assertTrue(answers.all { it.startsWith("HTTP/1.1 403 ") }, answers.toString())
        assertTrue(relay.requests.isEmpty())
    }

    @Test
    fun refusesRequestsThatAreNotConnect() {
        val answer =
            session { _, bridge ->
                local(bridge).use { socket ->
                    socket.outputStream.write(
                        "GET http://images.test/ HTTP/1.1\r\nHost: images.test\r\n\r\n".toByteArray(),
                    )
                    readHead(socket.inputStream).lineSequence().first()
                }
            }

        assertTrue(answer.startsWith("HTTP/1.1 400 "), answer)
        assertTrue(relay.requests.isEmpty())
    }

    @Test
    fun plainTextNeverEntersATunnel() {
        val ended =
            session { _, bridge ->
                local(bridge).use { socket ->
                    assertEquals(
                        "HTTP/1.1 200 Connection established",
                        socket.connect(authorization = bridge.proxyAuthorization),
                    )
                    socket.outputStream.write("GET / HTTP/1.1\r\nHost: images.test\r\n\r\n".toByteArray())
                    socket.inputStream.read()
                }
            }

        assertEquals(-1, ended)
        assertTrue(images.connections.isEmpty())
    }

    @Test
    fun listensOnlyOn127001AndOnlyDuringTheSession() {
        val port =
            session { _, bridge ->
                // All of 127/8 is loopback on Linux: a wildcard or 127/8 listener would take this.
                assertFailsWith<ConnectException> { Socket(InetAddress.getByName("127.0.0.2"), bridge.port).close() }
                local(bridge).close()
                bridge.port
            }

        assertFailsWith<ConnectException> { Socket(BridgeAddress.HOST, port).close() }
    }

    @Test
    fun theSessionsEndClosesItsTunnels() {
        val socket =
            session { _, bridge ->
                local(bridge).also { it.connect(authorization = bridge.proxyAuthorization) }
            }

        socket.use {
            assertTrue(
                runCatching { it.inputStream.read() }.let { read ->
                    read.isFailure ||
                        read.getOrNull() == -1
                },
            )
        }
    }

    @Test
    fun tunnelsBeyondTheLimitWaitThenGetBusy() {
        val limits = BridgeLimits(maxTunnels = 1, queueTimeoutMillis = 300)
        val answers =
            session(limits) { _, bridge ->
                local(bridge).use { first ->
                    val opened = first.connect(authorization = bridge.proxyAuthorization)
                    val second =
                        local(bridge).use { it.connect(authorization = bridge.proxyAuthorization) }
                    listOf(opened, second)
                }
            }

        assertEquals("HTTP/1.1 200 Connection established", answers[0])
        assertTrue(answers[1].startsWith("HTTP/1.1 503 "), answers[1])
    }

    @Test
    fun aTunnelEndsAfterItsLifetime() {
        val ended =
            session(BridgeLimits(tunnelLifetimeMillis = 300)) { _, bridge ->
                local(bridge).use { socket ->
                    socket.connect(authorization = bridge.proxyAuthorization)
                    socket.soTimeout = 5_000
                    try {
                        socket.inputStream.read()
                    } catch (expected: IOException) {
                        -1
                    }
                }
            }

        assertEquals(-1, ended)
    }
}

/** Builds clients with [clients] and keeps the latest bridge address for raw connections. */
class CapturingClients(
    private val clients: BridgeClients,
) : BridgeClients by clients {
    @Volatile
    lateinit var address: BridgeAddress

    override fun client(bridge: BridgeAddress): HttpClient = clients.client(bridge).also { address = bridge }
}
