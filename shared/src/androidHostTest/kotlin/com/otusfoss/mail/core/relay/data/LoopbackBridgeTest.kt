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
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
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

    @Test
    fun refusesAConnectWithoutTheSecret() {
        val answers =
            session { _, bridge ->
                listOf(null, "Basic b3R1czp3cm9uZw==", bridge.proxyAuthorization + "x").map { authorization ->
                    local(bridge).use { it.askForTunnel(authorization = authorization) }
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
                    local(bridge).use { it.askForTunnel(target, bridge.proxyAuthorization) }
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
                    val answer = socket.askForTunnel(authorization = bridge.proxyAuthorization)
                    assertEquals(ESTABLISHED, answer)
                    socket.outputStream.write("GET / HTTP/1.1\r\nHost: images.test\r\n\r\n".toByteArray())
                    closedByPeer(socket)
                }
            }

        assertTrue(ended)
        assertTrue(images.connections.isEmpty())
    }

    @Test
    fun listensOnlyOn127001AndOnlyDuringTheSession() {
        val bridge =
            session { _, bridge ->
                // On Linux all of 127/8 is loopback, so a wildcard or 127/8 listener would take this.
                // Where 127.0.0.2 is not a local address, there is nothing to check.
                val other = InetAddress.getByName("127.0.0.2")
                if (isLocal(other)) assertFailsWith<ConnectException> { Socket(other, bridge.port).close() }
                // The probe sees the live bridge, so its answer after the session means something.
                assertTrue(servesTunnels(bridge))
                bridge
            }

        // Another process may take the freed port at once, so the check is that nothing there
        // still opens a tunnel for this session's secret, not that the connection is refused.
        assertFalse(servesTunnels(bridge))
        assertEquals(1, relay.requests.size)
    }

    /** Whether [bridge]'s port still opens a tunnel for its secret, as the session's bridge would. */
    private fun servesTunnels(bridge: BridgeAddress): Boolean {
        val socket =
            try {
                local(bridge)
            } catch (expected: ConnectException) {
                return false
            }
        return socket.use {
            it.soTimeout = PROBE_MILLIS
            runCatching { it.askForTunnel(authorization = bridge.proxyAuthorization) }.getOrNull() == ESTABLISHED
        }
    }

    @Test
    fun theSessionsEndClosesItsTunnels() {
        val socket =
            session { _, bridge ->
                val open = local(bridge)
                assertEquals(ESTABLISHED, open.askForTunnel(authorization = bridge.proxyAuthorization))
                open
            }

        socket.use { assertTrue(closedByPeer(it)) }
    }

    @Test
    fun tunnelsBeyondTheLimitWaitThenGetBusy() {
        val limits = BridgeLimits(maxTunnels = 1, queueTimeoutMillis = 300)
        val answers =
            session(limits) { _, bridge ->
                local(bridge).use { first ->
                    val opened = first.askForTunnel(authorization = bridge.proxyAuthorization)
                    val second = local(bridge).use { it.askForTunnel(authorization = bridge.proxyAuthorization) }
                    listOf(opened, second)
                }
            }

        assertEquals(ESTABLISHED, answers[0])
        assertTrue(answers[1].startsWith("HTTP/1.1 503 "), answers[1])
    }

    @Test
    fun aTunnelEndsAfterItsLifetime() {
        val ended =
            session(BridgeLimits(tunnelLifetimeMillis = 300)) { _, bridge ->
                local(bridge).use { socket ->
                    socket.askForTunnel(authorization = bridge.proxyAuthorization)
                    closedByPeer(socket)
                }
            }

        assertTrue(ended)
    }
}

const val ESTABLISHED = "HTTP/1.1 200 Connection established"

/**
 * Builds clients with [clients] and keeps the latest bridge address for raw connections; [secured]
 * says whether the clients send the bridge's secret, which on Android they always do.
 */
class CapturingClients(
    private val clients: BridgeClients,
    private val secured: Boolean = true,
) : BridgeClients by clients {
    @Volatile
    lateinit var address: BridgeAddress

    override val sendsProxyAuthorization: Boolean get() = secured

    override fun client(bridge: BridgeAddress): HttpClient {
        address = bridge
        return clients.client(bridge)
    }
}

/** Sends a CONNECT for [target], with [authorization] when given, and returns the answer's status line. */
fun Socket.askForTunnel(
    target: String = "images.test:443",
    authorization: String?,
): String {
    val auth = authorization?.let { "Proxy-Authorization: $it\r\n" }.orEmpty()
    outputStream.write("CONNECT $target HTTP/1.1\r\nHost: $target\r\n$auth\r\n".toByteArray())
    return readHead(inputStream).lineSequence().first()
}

/**
 * Whether the other side closes [socket] within five seconds: an end of stream or a reset. Waiting
 * in vain fails the test instead of counting as closed.
 */
fun closedByPeer(socket: Socket): Boolean {
    socket.soTimeout = CLOSE_WAIT_MILLIS
    return try {
        socket.inputStream.read() == -1
    } catch (timeout: SocketTimeoutException) {
        throw AssertionError("The socket stayed open", timeout)
    } catch (expected: IOException) {
        true
    }
}

/** Whether [address] belongs to this machine, so a listener could bind it. */
private fun isLocal(address: InetAddress): Boolean = runCatching { ServerSocket(0, 1, address).close() }.isSuccess

private const val CLOSE_WAIT_MILLIS = 5_000
private const val PROBE_MILLIS = 2_000
