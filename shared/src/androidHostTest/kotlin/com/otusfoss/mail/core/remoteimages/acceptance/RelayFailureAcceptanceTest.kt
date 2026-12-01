package com.otusfoss.mail.core.remoteimages.acceptance

import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.testing.relay.ImageRelayPipeline
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.ADA
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.image
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.mail
import io.ktor.client.request.get
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * mail#152 check 4, through the whole relay route: a relay that is down or refuses leaves the
 * images as placeholders, and nothing reaches the image host, directly or otherwise.
 */
@RunWith(RobolectricTestRunner::class)
class RelayFailureAcceptanceTest {
    @Test
    fun aRelayThatIsDownLeavesPlaceholdersAndNothingGoesDirect() =
        ImageRelayPipeline().use { pipeline ->
            runBlocking {
                pipeline.relay.close()
                pipeline.start()
                pipeline.discover(mail("m1", "a.png", "b.png"))

                pipeline.runDue()

                assertPlaceholders(pipeline, ImageState.Queued)
            }
        }

    @Test
    fun refusalsLeavePlaceholdersAndNothingGoesDirect() =
        mapOf(
            FORBIDDEN to ImageState.Failed,
            PROXY_AUTHENTICATION_REQUIRED to ImageState.Queued,
            BAD_GATEWAY to ImageState.Queued,
        ).forEach { (status, placeholder) ->
            ImageRelayPipeline().use { pipeline ->
                runBlocking {
                    pipeline.relay.decide = { status }
                    pipeline.start()
                    pipeline.discover(mail("m1", "a.png", "b.png"))

                    pipeline.runDue()

                    assertPlaceholders(pipeline, placeholder)
                    assertTrue(pipeline.relay.requests.isNotEmpty(), "status $status")
                }
            }
        }

    @Test
    fun aRelaySessionCannotReachTheImageHostDirectly() =
        ImageRelayPipeline().use { pipeline ->
            runBlocking {
                pipeline.relay.close()
                val direct =
                    listOf("127.0.0.1", "localhost", "images.test").map { name ->
                        pipeline.transport.session(pipeline.endpoint, ADA) { session ->
                            session.allow(name)
                            runCatching { session.client.get("https://$name:${pipeline.host.port}/a.png") }
                        }
                    }

                assertTrue(direct.all { it.isFailure })
                assertEquals(0, pipeline.host.connections.get())
                assertTrue(pipeline.bridgeSockets.connects.isNotEmpty())
                pipeline.assertNothingWentDirect()
            }
        }

    /** Every image of m1 shows [placeholder], none is kept, and the image host saw nothing. */
    private suspend fun assertPlaceholders(
        pipeline: ImageRelayPipeline,
        placeholder: ImageState,
    ) {
        val urls = listOf(image("a.png"), image("b.png"))
        assertEquals(urls.associateWith { placeholder }, pipeline.states("m1"))
        urls.forEach { assertNull(pipeline.app.cache.read(ADA, it)) }
        assertEquals(0, pipeline.host.connections.get())
        assertTrue(pipeline.host.requests.isEmpty())
        pipeline.assertNothingWentDirect()
    }

    private companion object {
        const val FORBIDDEN = 403
        const val PROXY_AUTHENTICATION_REQUIRED = 407
        const val BAD_GATEWAY = 502
    }
}
