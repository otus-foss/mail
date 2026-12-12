package com.otusfoss.mail.core.remoteimages.acceptance

import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.core.remoteimages.domain.MAX_IMAGE_BYTES
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.testing.relay.HostAnswer
import com.otusfoss.mail.testing.relay.ImageRelayPipeline
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.ADA
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.image
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.mail
import com.otusfoss.mail.testing.relay.RecordingImageHost
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * mail#152 check 7, through the whole relay route: requests carry no cookie, Referer, or
 * credential; every redirect is checked again; local and plain-text destinations never reach the
 * relay; and an image over the size limit is not kept.
 */
@RunWith(RobolectricTestRunner::class)
class FetchSafetyAcceptanceTest {
    private val pipeline = ImageRelayPipeline()

    @AfterTest
    fun close() = pipeline.close()

    @Test
    fun cookiesTheHostSetsAreNeverSentBackAndNoRefererGoes() =
        runBlocking {
            pipeline.start()
            pipeline.discover(mail("m1", "a.png", "b.png"))
            pipeline.runDue()
            pipeline.app.images.loadNow(MessageKey(ADA, "m2"), listOf(image("c.png")))

            assertEquals(3, pipeline.host.requests.size)
            pipeline.host.requests.forEach { request ->
                listOf("Cookie", "Referer", "Origin", "Authorization").forEach { name ->
                    assertEquals(emptyList(), request.header(name), "${request.target} sent $name")
                }
                assertEquals(listOf("Mozilla/5.0"), request.header("User-Agent"))
                assertEquals(listOf("en"), request.header("Accept-Language"))
            }
        }

    @Test
    fun redirectsAreCheckedAgainAndNeverDropToPlainHttp() =
        runBlocking {
            pipeline.host.answer = { request ->
                when (request.target) {
                    "/hop.png" -> HostAnswer.redirect("https://images.test/final.png")
                    "/down.png" -> HostAnswer.redirect("http://images.test/plain.png")
                    "/inside.png" -> HostAnswer.redirect("https://127.0.0.1/admin.png")
                    "/near.png" -> HostAnswer.redirect("https://localhost/admin.png")
                    else -> loopOrImage(request.target)
                }
            }
            pipeline.start()
            pipeline.discover(mail("m1", "hop.png", "down.png", "inside.png", "near.png", "loop0"))

            pipeline.runDue()

            val failed = listOf("down.png", "inside.png", "near.png", "loop0").map(::image)
            val expected = failed.associateWith { ImageState.Failed } + (image("hop.png") to ImageState.Cached)
            assertEquals(expected, pipeline.states("m1"))
            failed.forEach { assertNull(pipeline.app.cache.read(ADA, it)) }
            assertTrue("/final.png" in pipeline.host.targets)
            assertTrue("/plain.png" !in pipeline.host.targets)
            // The first address and three redirects, and no fourth.
            assertEquals(listOf("/loop0", "/loop1", "/loop2", "/loop3"), pipeline.host.targets.filter { "loop" in it })
            assertTrue(pipeline.relay.requests.all { it.requestLine == "CONNECT images.test:443 HTTP/1.1" })
            pipeline.assertNothingWentDirect()
        }

    @Test
    fun localAndPlainDestinationsNeverReachTheRelay() =
        runBlocking {
            pipeline.start()
            pipeline.discover(mail("m1").copy(images = REFUSED_ADDRESSES + PLAIN + image("ok.png")))

            pipeline.runDue()

            val expected =
                REFUSED_ADDRESSES.associateWith { ImageState.Failed } + (image("ok.png") to ImageState.Cached)
            assertEquals(expected, pipeline.states("m1"))
            assertEquals(1 to 1, pipeline.traffic())
            assertEquals(listOf("/ok.png"), pipeline.host.targets)
            assertTrue(pipeline.relay.requests.all { it.requestLine == "CONNECT images.test:443 HTTP/1.1" })
            pipeline.assertNothingWentDirect()
        }

    @Test
    fun anImageOverTheSizeLimitIsNotKept() =
        runBlocking {
            pipeline.host.answer = { HostAnswer.image(RecordingImageHost.IMAGE + ByteArray(MAX_IMAGE_BYTES.toInt())) }
            pipeline.start()
            pipeline.discover(mail("m1", "huge.png"))

            pipeline.runDue()

            assertEquals(mapOf(image("huge.png") to ImageState.Failed), pipeline.states("m1"))
            assertNull(pipeline.app.cache.read(ADA, image("huge.png")))
        }

    /** `/loopN` redirects to `/loopN+1` without end; anything else is the image. */
    private fun loopOrImage(target: String): HostAnswer {
        val step = target.removePrefix("/loop").toIntOrNull() ?: return HostAnswer.image()
        return HostAnswer.redirect("/loop${step + 1}")
    }

    private companion object {
        /** `https` addresses refused before any request: local, numeric, other ports, user names. */
        val REFUSED_ADDRESSES =
            listOf(
                "https://127.0.0.1/a.png",
                "https://localhost/b.png",
                "https://[::1]/c.png",
                "https://10.0.0.1/d.png",
                "https://router.local/e.png",
                "https://images.test:8443/f.png",
                "https://user@images.test/g.png",
            )

        /** A plain `http` image, which is never queued. */
        const val PLAIN = "http://images.test/h.png"
    }
}
