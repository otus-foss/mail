package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.TunnelFailure
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * OkHttp through the bridge through a fake relay to a fake image host, all over real TLS on
 * 127.0.0.1, on Robolectric's Android 15 with Conscrypt.
 */
@RunWith(RobolectricTestRunner::class)
class RelayTunnelsTest {
    private val images = FakeImageHost()
    private val relay = FakeRelay(images.port)
    private val endpoint = RelayEndpoint("127.0.0.1", relay.port, RelayAuth.PrivacyPass)
    private val credentials = CountingCredentials()
    private val tunnels =
        RelayTunnels(
            credentials,
            TlsRelayConnector(TestTls.trust("relay")),
            OkHttpBridgeClients(TestTls.trust("images")),
        )

    @AfterTest
    fun closeServers() {
        relay.close()
        images.close()
    }

    private fun fetch(allow: Boolean = true): Pair<Result<ByteArray>, TunnelFailure?> =
        runBlocking {
            tunnels.session(endpoint, "login-1") { session ->
                if (allow) session.allow("Images.Test")
                val result = runCatching { session.client.get("https://images.test/pixel.png").bodyAsBytes() }
                result to session.lastFailure
            }
        }

    @Test
    fun fetchesAnImageThroughTheRelay() {
        val (result, failure) = fetch()

        assertContentEquals(FakeImageHost.IMAGE, result.getOrThrow())
        assertNull(failure)
        assertEquals(listOf("GET /pixel.png HTTP/1.1"), images.requests)
        assertEquals(1, credentials.handedOut)
    }

    @Test
    fun theRelaySeesOnlyTheTargetAndTheToken() {
        fetch().first.getOrThrow()

        val request = relay.requests.single()
        assertEquals("CONNECT images.test:443 HTTP/1.1", request.requestLine)
        assertEquals(
            listOf("Host" to "images.test:443", "Proxy-Authorization" to "PrivateToken token=\"t1\""),
            request.headers,
        )
        assertEquals(0, relay.notTls.get())
    }

    @Test
    fun retriesOnceWithANewTokenAfter407() {
        relay.decide = { if (it.headers.contains("Proxy-Authorization" to "PrivateToken token=\"t1\"")) 407 else 200 }

        val (result, failure) = fetch()

        assertContentEquals(FakeImageHost.IMAGE, result.getOrThrow())
        assertNull(failure)
        assertEquals(listOf("PrivateToken token=\"t1\""), credentials.rejected)
        assertEquals(2, relay.requests.size)
    }

    @Test
    fun twoRejectionsAreUnauthorizedAndNothingGoesDirect() {
        relay.decide = { 407 }

        val (result, failure) = fetch()

        assertTrue(result.isFailure)
        assertEquals(TunnelFailure.Unauthorized, failure)
        assertEquals(2, credentials.rejected.size)
        assertTrue(images.connections.isEmpty())
    }

    @Test
    fun refusalsBecomeTunnelFailuresAndNothingGoesDirect() {
        mapOf(
            403 to TunnelFailure.Forbidden,
            429 to TunnelFailure.Busy,
            502 to TunnelFailure.Upstream,
            503 to TunnelFailure.Busy,
            504 to TunnelFailure.Upstream,
        ).forEach { (status, expected) ->
            relay.decide = { status }

            val (result, failure) = fetch()

            assertTrue(result.isFailure, "status $status")
            assertEquals(expected, failure, "status $status")
        }
        assertTrue(images.connections.isEmpty())
    }

    @Test
    fun anOpenedTunnelClearsAnEarlierFailure() {
        relay.decide =
            { request ->
                if (request.headers.contains("Proxy-Authorization" to "PrivateToken token=\"t1\"")) 403 else 200
            }
        val failures =
            runBlocking {
                tunnels.session(endpoint, "login-1") { session ->
                    session.allow("images.test")
                    runCatching { session.client.get("https://images.test/one.png").bodyAsBytes() }
                    val afterRefusal = session.lastFailure
                    session.client.get("https://images.test/two.png").bodyAsBytes()
                    afterRefusal to session.lastFailure
                }
            }

        assertEquals(TunnelFailure.Forbidden to null, failures)
    }

    @Test
    fun noTokenMeansNoTunnel() {
        val empty =
            RelayTunnels(
                CountingCredentials(available = 0),
                TlsRelayConnector(TestTls.trust("relay")),
                OkHttpBridgeClients(),
            )
        val (result, failure) =
            runBlocking {
                empty.session(endpoint, "login-1") { session ->
                    session.allow("images.test")
                    runCatching { session.client.get("https://images.test/pixel.png") } to session.lastFailure
                }
            }

        assertTrue(result.isFailure)
        assertEquals(TunnelFailure.Unauthorized, failure)
        assertTrue(relay.requests.isEmpty())
    }

    @Test
    fun anUnreachableRelayIsReportedAndNothingGoesDirect() {
        relay.close()

        val (result, failure) = fetch()

        assertTrue(result.isFailure)
        assertEquals(TunnelFailure.Unreachable, failure)
        assertEquals(0, credentials.handedOut)
        assertTrue(images.connections.isEmpty())
    }

    @Test
    fun aHostTheSessionDidNotAllowGetsNoTunnel() {
        val (result, failure) = fetch(allow = false)

        assertNotNull(result.exceptionOrNull())
        assertEquals(TunnelFailure.Forbidden, failure)
        assertTrue(relay.requests.isEmpty())
        assertEquals(0, credentials.handedOut)
    }
}
