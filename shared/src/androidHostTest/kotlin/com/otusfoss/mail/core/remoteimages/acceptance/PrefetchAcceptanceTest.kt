package com.otusfoss.mail.core.remoteimages.acceptance

import com.otusfoss.mail.core.remoteimages.domain.ImageState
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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/**
 * mail#152 checks 1 and 2, through the whole relay route: read and unread mail get the same
 * background prefetch, and once it is cached, reading a message makes no request anywhere.
 */
@RunWith(RobolectricTestRunner::class)
class PrefetchAcceptanceTest {
    private val pipeline = ImageRelayPipeline()

    @AfterTest
    fun close() = pipeline.close()

    @Test
    fun readAndUnreadMailGetTheSamePrefetch() =
        runBlocking {
            pipeline.start()
            pipeline.discover(mail("unread", "u.png", read = false), mail("read", "r.png", read = true))

            val queued =
                pipeline.app
                    .jobs()
                    .values
                    .associateBy { it.emailId }
            assertEquals(setOf("unread", "read"), queued.keys)
            assertEquals(listOf(image("u.png")), queued.getValue("unread").waiting)
            assertEquals(listOf(image("r.png")), queued.getValue("read").waiting)
            assertEquals(0 to 0, pipeline.traffic())

            pipeline.runDue()

            assertEquals(setOf("/u.png", "/r.png"), pipeline.host.targets.toSet())
            listOf("unread" to "u.png", "read" to "r.png").forEach { (id, name) ->
                assertEquals(mapOf(image(name) to ImageState.Cached), pipeline.states(id))
                assertContentEquals(
                    RecordingImageHost.IMAGE,
                    pipeline.app.cache
                        .read(ADA, image(name))
                        ?.bytes,
                )
            }
            pipeline.assertNothingWentDirect()
        }

    @Test
    fun readingCachedImagesMakesNoRequest() =
        runBlocking {
            pipeline.start()
            pipeline.discover(mail("m1", "a.png", "b.png"))
            pipeline.runDue()
            assertEquals(
                ImageState.Cached,
                pipeline
                    .states("m1")
                    .values
                    .distinct()
                    .single(),
            )
            val fetched = pipeline.traffic()
            assertEquals(2 to 2, fetched)

            // Opening, reopening, scrolling, and expanding only observe the states and read the cache.
            repeat(READS) { pipeline.open("m1") }
            pipeline.restart()
            repeat(READS) { pipeline.open("m1") }

            assertEquals(fetched, pipeline.traffic())
            assertEquals(2, pipeline.host.requests.size)
            pipeline.assertNothingWentDirect()
        }

    private companion object {
        const val READS = 4
    }
}
