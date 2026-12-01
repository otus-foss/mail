package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/**
 * TLS between a session's client and an image host, inside the tunnel. Counts the image host's full
 * handshakes, so it runs on the JDK's TLS provider, as [TlsResumptionTest] explains. The image host
 * closes every connection, so each request is a new tunnel and a new handshake that could resume.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ImageTlsIsolationTest {
    private val images = FakeImageHost()
    private val relay = FakeRelay(images.port)
    private val endpoint = RelayEndpoint("127.0.0.1", relay.port, RelayAuth.PrivacyPass)
    private val tunnels =
        RelayTunnels(
            CountingCredentials(),
            TlsRelayConnector(TestTls.trust("relay")),
            OkHttpBridgeClients(TestTls.trust("images")),
        )

    @AfterTest
    fun closeServers() {
        relay.close()
        images.close()
    }

    private fun fetchInOneSession(count: Int) =
        runBlocking {
            tunnels.session(endpoint, "login-1") { session ->
                session.allow("images.test")
                repeat(count) {
                    assertContentEquals(
                        FakeImageHost.IMAGE,
                        session.client.get("https://images.test/$it.png").bodyAsBytes(),
                    )
                }
            }
        }

    @Test
    fun noSessionResumesAnotherSessionsTlsWithAnImageHost() {
        fetchInOneSession(count = 1)
        fetchInOneSession(count = 1)

        assertEquals(2, images.requests.size)
        assertEquals(2, images.fullHandshakes.get())
    }

    @Test
    fun withinOneSessionTlsMayResumeWhichIsWhatTheCountCatches() {
        fetchInOneSession(count = 2)

        assertEquals(2, images.requests.size)
        assertEquals(1, images.fullHandshakes.get())
    }
}
