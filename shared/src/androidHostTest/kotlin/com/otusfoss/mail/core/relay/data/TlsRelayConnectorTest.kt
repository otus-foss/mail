package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.ServerSocket
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Runs on Robolectric's Android 15 with Conscrypt, Android's TLS provider, on both sides, so the
 * connector takes its Android 10+ ALPN path.
 */
@RunWith(RobolectricTestRunner::class)
class TlsRelayConnectorTest {
    private val relay = FakeRelay(imagePort = 0)
    private val endpoint = RelayEndpoint("127.0.0.1", relay.port, RelayAuth.None)

    @AfterTest
    fun closeRelay() = relay.close()

    @Test
    fun negotiatesTls13WithAlpnAndChecksTheCertificate() =
        runBlocking {
            val http = ConnectionRelayHttp(TlsRelayConnector(TestTls.trust("relay")))
            val response = http.exchange(endpoint, RelayRequest("GET", "/healthz"))

            assertEquals("ok", response.body.decodeToString())
            val request = relay.requests.single()
            assertEquals("TLSv1.3", request.protocol)
            assertEquals("http/1.1", request.alpn)
        }

    @Test
    fun refusesACertificateForAnotherHost() {
        FakeRelay(imagePort = 0, identity = "other").use { other ->
            val connector = TlsRelayConnector(TestTls.trust("other"))
            assertFailsWith<RelayUnreachable> { runBlocking { connector.connect(endpoint.copy(port = other.port)) } }
            assertTrue(other.requests.isEmpty())
        }
    }

    @Test
    fun refusesACertificateTheSystemDoesNotTrust() {
        assertFailsWith<RelayUnreachable> { runBlocking { TlsRelayConnector().connect(endpoint) } }
        assertEquals(0, relay.requests.size)
    }

    @Test
    fun anUnreachableRelayFails() {
        val closedPort = ServerSocket(0).use { it.localPort }
        val connector = TlsRelayConnector(TestTls.trust("relay"))
        assertFailsWith<RelayUnreachable> { runBlocking { connector.connect(endpoint.copy(port = closedPort)) } }
    }

    @Test
    fun keepsOnlyAeadSuites() {
        assertTrue(isAeadSuite("TLS_AES_128_GCM_SHA256"))
        assertTrue(isAeadSuite("TLS_CHACHA20_POLY1305_SHA256"))
        assertTrue(isAeadSuite("TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256"))
        assertTrue(isAeadSuite("TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384"))
        assertFalse(isAeadSuite("TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA"))
        assertFalse(isAeadSuite("TLS_RSA_WITH_AES_128_GCM_SHA256"))
    }
}
