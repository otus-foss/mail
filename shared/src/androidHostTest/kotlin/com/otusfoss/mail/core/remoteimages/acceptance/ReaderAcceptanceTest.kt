package com.otusfoss.mail.core.remoteimages.acceptance

import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.testing.relay.HostAnswer
import com.otusfoss.mail.testing.relay.ImageRelayPipeline
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.ADA
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.image
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.mail
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/**
 * mail#152 check 3, through the whole relay route: opening a message whose images are waiting,
 * failed, or expired neither starts nor brings forward a request. Only the scheduled run fetches.
 */
@RunWith(RobolectricTestRunner::class)
class ReaderAcceptanceTest {
    private val pipeline = ImageRelayPipeline()

    @AfterTest
    fun close() = pipeline.close()

    @Test
    fun waitingImagesLoadOnlyWhenTheirRunIsDue() =
        runBlocking {
            pipeline.start()
            pipeline.discover(mail("m1", "a.png"))
            val due =
                pipeline.app
                    .jobs()
                    .values
                    .single()
                    .due

            assertEquals(mapOf(image("a.png") to ImageState.Queued), pipeline.states("m1"))
            pipeline.open("m1")
            pipeline.clock.now = due - 1.seconds
            pipeline.open("m1")
            // A sync that ends just before the due time fetches nothing either.
            pipeline.app.prefetcher.run()
            assertNull(pipeline.app.cache.read(ADA, image("a.png")))
            assertEquals(0 to 0, pipeline.traffic())

            pipeline.clock.now = due
            pipeline.app.prefetcher.run()

            assertEquals(1 to 1, pipeline.traffic())
            assertEquals(mapOf(image("a.png") to ImageState.Cached), pipeline.states("m1"))
        }

    @Test
    fun aFailedImageIsNotRetriedByOpening() =
        runBlocking {
            pipeline.host.answer = { HostAnswer(404) }
            pipeline.start()
            pipeline.discover(mail("m1", "gone.png"))
            pipeline.runDue()
            val failed = pipeline.traffic()

            assertEquals(mapOf(image("gone.png") to ImageState.Failed), pipeline.states("m1"))
            repeat(OPENS) { pipeline.open("m1") }
            pipeline.restart()
            pipeline.open("m1")
            pipeline.clock.now += 1.hours
            pipeline.app.prefetcher.run()

            assertEquals(1 to 1, failed)
            assertEquals(failed, pipeline.traffic())
        }

    @Test
    fun aRetryWaitsForItsOwnTimeWhateverTheReaderDoes() =
        runBlocking {
            pipeline.relay.decide = { BAD_GATEWAY }
            pipeline.start()
            pipeline.discover(mail("m1", "a.png"))
            pipeline.runDue()
            val retryAt =
                pipeline.app
                    .jobs()
                    .values
                    .single()
                    .due

            assertEquals(mapOf(image("a.png") to ImageState.Queued), pipeline.states("m1"))
            repeat(OPENS) { pipeline.open("m1") }
            pipeline.app.prefetcher.run()
            assertEquals(1 to 0, pipeline.traffic())

            pipeline.relay.decide = { OK }
            pipeline.clock.now = retryAt
            pipeline.app.prefetcher.run()

            assertEquals(2 to 1, pipeline.traffic())
            assertEquals(mapOf(image("a.png") to ImageState.Cached), pipeline.states("m1"))
        }

    @Test
    fun anExpiredMessageIsNeverFetched() =
        runBlocking {
            pipeline.start()
            pipeline.discover(mail("m1", "a.png"))

            pipeline.clock.now += 8.days
            pipeline.app.prefetcher.run()
            pipeline.open("m1")

            assertEquals(emptyMap(), pipeline.states("m1"))
            assertEquals(0 to 0, pipeline.traffic())
        }

    private companion object {
        const val OPENS = 4
        const val OK = 200
        const val BAD_GATEWAY = 502
    }
}
