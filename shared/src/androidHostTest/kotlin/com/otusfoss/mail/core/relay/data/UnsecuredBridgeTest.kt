package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.TunnelFailure
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.Socket
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The bridge as on iOS, where the session's client cannot send the secret, and its cap on CONNECT
 * heads in progress, which holds in both modes.
 */
@RunWith(RobolectricTestRunner::class)
class UnsecuredBridgeTest {
    private val images = FakeImageHost()
    private val relay = FakeRelay(images.port)
    private val endpoint = RelayEndpoint("127.0.0.1", relay.port, RelayAuth.PrivacyPass)

    @AfterTest
    fun closeServers() {
        relay.close()
        images.close()
    }

    private fun <T> session(
        limits: BridgeLimits = BridgeLimits(),
        secured: Boolean = false,
        block: (RelaySession, BridgeAddress) -> T,
    ): T =
        runBlocking {
            val clients = CapturingClients(OkHttpBridgeClients(TestTls.trust("images")), secured)
            val tunnels =
                RelayTunnels(CountingCredentials(), TlsRelayConnector(TestTls.trust("relay")), clients, limits)
            tunnels.session(endpoint, "login-1") { session ->
                session.allow("images.test")
                block(session, clients.address)
            }
        }

    private fun local(bridge: BridgeAddress) = Socket(BridgeAddress.HOST, bridge.port)

    @Test
    fun aHostNotAllowedLooksLikeAFailedTunnel() {
        val (answer, failure) =
            session { session, bridge ->
                local(bridge).use { it.askForTunnel("elsewhere.test:443", authorization = null) } to session.lastFailure
            }

        assertTrue(answer.startsWith("HTTP/1.1 502 "), answer)
        assertNull(failure)
        assertTrue(relay.requests.isEmpty())
    }

    @Test
    fun aSessionOpensOnlyAFewTunnels() {
        val (answers, failure) =
            session(BridgeLimits(minSessionTunnels = 2)) { session, bridge ->
                // One allowed host: three tunnels at most.
                List(4) { local(bridge).use { it.askForTunnel(authorization = null) } } to session.lastFailure
            }

        assertEquals(List(3) { ESTABLISHED }, answers.take(3))
        assertTrue(answers[3].startsWith("HTTP/1.1 502 "), answers[3])
        assertEquals(TunnelFailure.Busy, failure)
        assertEquals(3, relay.requests.size)
    }

    @Test
    fun connectionsBeyondTheHeadLimitAreClosedAtOnce() {
        val answer =
            session(BridgeLimits(maxPendingHeads = 1), secured = true) { _, bridge ->
                local(bridge).use { slow ->
                    // Give the bridge time to take the first connection's head slot.
                    Thread.sleep(SETTLE_MILLIS)
                    assertTrue(local(bridge).use(::closedByPeer))
                    slow.askForTunnel(authorization = bridge.proxyAuthorization)
                }
            }

        assertEquals(ESTABLISHED, answer)
    }

    private companion object {
        const val SETTLE_MILLIS = 300L
    }
}
