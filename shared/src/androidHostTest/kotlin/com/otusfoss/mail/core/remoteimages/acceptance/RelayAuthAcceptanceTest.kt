package com.otusfoss.mail.core.remoteimages.acceptance

import com.otusfoss.mail.core.relay.data.privacypass.IssuerKey
import com.otusfoss.mail.core.relay.data.privacypass.verifiesUnder
import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.testing.relay.ImageRelayPipeline
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.STATIC_TOKEN
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.image
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.mail
import com.otusfoss.mail.testing.relay.RecordingImageHost
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * mail#152 check 6, through the whole relay route: the Otus relay's Privacy Pass tokens and an own
 * relay's static token both fetch images, and either relay only ever reads `CONNECT host:443` with
 * `Host` and `Proxy-Authorization`: no address, cookie, mailbox credential, or image in the clear.
 */
@RunWith(RobolectricTestRunner::class)
class RelayAuthAcceptanceTest {
    @Test
    fun privacyPassTokensOpenOneTunnelEach() =
        ImageRelayPipeline(privacyPass = true).use { pipeline ->
            runBlocking {
                pipeline.relay.decide = { request ->
                    val token = request.headers.single { it.first == AUTH }.second
                    if (verifiesUnder(token, "127.0.0.1", IssuerKey.vector)) OK else PROXY_AUTHENTICATION_REQUIRED
                }

                fetchTwoImages(pipeline)

                val tokens =
                    pipeline.relay.requests.map { request ->
                        request.headers.single { it.first == AUTH }.second
                    }
                assertEquals(tokens.distinct(), tokens)
                assertTrue(pipeline.issuer.batches >= 1)
                val issuance =
                    pipeline.issuer.requests.joinToString {
                        "${it.path} ${it.headers} ${it.body.decodeToString()}"
                    }
                assertSeesNoSecret(issuance)
            }
        }

    @Test
    fun aStaticTokenOpensTheOwnRelay() =
        ImageRelayPipeline().use { pipeline ->
            runBlocking {
                pipeline.relay.decide = { request ->
                    if (request.headers.contains(AUTH to "Bearer $STATIC_TOKEN")) OK else PROXY_AUTHENTICATION_REQUIRED
                }

                fetchTwoImages(pipeline)

                assertTrue(pipeline.issuer.requests.isEmpty())
            }
        }

    /**
     * Fetches two private, tracked addresses through [pipeline]'s relay and checks what the relay
     * read: only the CONNECT heads, and tunnels whose bytes never show what the host received.
     */
    private suspend fun fetchTwoImages(pipeline: ImageRelayPipeline) {
        pipeline.start()
        pipeline.discover(mail("m1", PRIVATE_PATH, "$PRIVATE_PATH?$TRACKING"))

        pipeline.runDue()

        val urls = listOf(image(PRIVATE_PATH), image("$PRIVATE_PATH?$TRACKING"))
        assertEquals(urls.associateWith { ImageState.Cached }, pipeline.states("m1"))
        assertEquals(2, pipeline.relay.requests.size)
        pipeline.relay.requests.forEach { request ->
            assertEquals("CONNECT images.test:443 HTTP/1.1", request.requestLine)
            assertEquals(listOf("Host" to "images.test:443"), request.headers.filter { it.first != AUTH })
            assertEquals(1, request.headers.count { it.first == AUTH })
        }
        assertEquals(setOf("/$PRIVATE_PATH", "/$PRIVATE_PATH?$TRACKING"), pipeline.host.targets.toSet())
        assertTrue(pipeline.relay.piped.isNotEmpty())
        assertEquals(0, pipeline.relay.notTls.get())
        assertSeesNoSecret(pipeline.relay.piped.toString(Charsets.ISO_8859_1))
        assertSeesNoSecret(pipeline.relay.requests.joinToString { "${it.requestLine} ${it.headers}" })
        pipeline.assertNothingWentDirect()
    }

    /** Whether [seen], what a relay read, shows none of the image address, the cookie, the image, or Ada's password. */
    private fun assertSeesNoSecret(seen: String) {
        listOf(PRIVATE_PATH, TRACKING, RecordingImageHost.COOKIE, RecordingImageHost.IMAGE_MARKER, ADA_PASSWORD)
            .forEach { secret -> assertFalse(secret in seen, "the relay read $secret") }
    }

    private companion object {
        const val AUTH = "Proxy-Authorization"
        const val OK = 200
        const val PROXY_AUTHENTICATION_REQUIRED = 407
        const val PRIVATE_PATH = "private-path-3b9c.png"
        const val TRACKING = "recipient=ada-77e1"

        /** The password `adaLogins` saves, which no relay may ever read. */
        const val ADA_PASSWORD = "secret"
    }
}
