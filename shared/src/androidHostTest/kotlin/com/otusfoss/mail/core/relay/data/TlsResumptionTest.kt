package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Counts full handshakes at the relay: a resumed session sends no certificate, so the relay's key
 * manager is not asked. Conscrypt asks its key manager before it decides to resume, so this test
 * runs on the JDK's TLS provider, where the count is exact.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TlsResumptionTest {
    private val relay = FakeRelay(imagePort = 0)
    private val endpoint = RelayEndpoint("127.0.0.1", relay.port, RelayAuth.None)

    @AfterTest
    fun closeRelay() = relay.close()

    @Test
    fun noConnectionResumesAnEarlierSession() =
        runBlocking {
            val http = ConnectionRelayHttp(TlsRelayConnector(TestTls.trust("relay")))
            repeat(3) {
                assertEquals("ok", http.exchange(endpoint, RelayRequest("GET", "/healthz")).body.decodeToString())
            }

            assertEquals(3, relay.fullHandshakes.get())
            assertEquals(listOf("TLSv1.3"), relay.requests.map { it.protocol }.distinct())
        }

    @Test
    fun aSharedContextWouldResumeWhichIsWhatTheCountCatches() {
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(TestTls.trust("relay")), null) }
        repeat(2) {
            (context.socketFactory.createSocket("127.0.0.1", relay.port) as SSLSocket).use { socket ->
                socket.outputStream.write("GET /healthz HTTP/1.1\r\nHost: x\r\n\r\n".toByteArray())
                // Reading the answer takes in the session ticket the relay sent after the handshake.
                socket.inputStream.readBytes()
            }
        }

        assertEquals(1, relay.fullHandshakes.get())
    }
}
