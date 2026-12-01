package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.METERED_DAILY_BYTES
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.QueuedState
import com.otusfoss.mail.core.settings.domain.ImageRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrefetchSafetyTest {
    private val m1 = MessageKey("ada", "m1")

    @Test
    fun aCacheThatCannotWriteCountsAttemptsAndGivesUp() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.cache.full = true
            repeat(6) { harness.runLater() }
            assertEquals(3, harness.fetcher.calls.size)
            assertEquals(QueuedState.Failed, harness.imageOf("m1"))
        }

    @Test
    fun aRunCutShortStillCountsItsAttemptAndKeepsWhatItGot() =
        runTest {
            val harness = queued(TestMail("m1", images = listOf("https://a.example/1.png", "https://b.example/2.png")))
            harness.network.metered = true
            harness.fetcher.during = { throw CancellationException("the task expired") }
            harness.runLater()
            val job = harness.jobs.getValue(m1)
            assertEquals(1, job.attempts)
            assertTrue(job.due > harness.clock.now)
            assertEquals(1, harness.cache.images.size)
            assertEquals(METERED_DAILY_BYTES - TEST_IMAGE_BYTES, harness.facts.read().meteredLeft(harness.clock.now))
            harness.fetcher.during = {}
            harness.runLater()
            assertEquals(
                1,
                harness.fetcher.calls
                    .last()
                    .size,
            )
        }

    @Test
    fun failedImagesStillCountTheirBytes() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.network.metered = true
            harness.fetcher.answer = { ImageFetch.Failed(FetchFailure.Refused) }
            harness.runLater()
            assertEquals(METERED_DAILY_BYTES - TEST_IMAGE_BYTES, harness.facts.read().meteredLeft(harness.clock.now))
        }

    @Test
    fun mailMovedToSpamOrDestroyedBeforeItsTimeIsNotFetched() =
        runTest {
            val harness = queued(TestMail("m1"), TestMail("m2"), TestMail("m3"))
            harness.server.move("m1", "j")
            harness.server.destroy("m2")
            harness.runLater()
            assertEquals(listOf(listOf("https://img.example.com/m3.png")), harness.fetcher.calls)
            assertEquals(setOf(MessageKey("ada", "m3")), harness.jobs.keys)
        }

    @Test
    fun aStricterRuleDropsQueuedMail() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.behavior = harness.behavior.copy(remoteImages = RemoteImages.Never)
            harness.runLater()
            assertEquals(emptyList(), harness.fetcher.calls)
            assertEquals(emptyMap(), harness.jobs)
        }

    @Test
    fun ownMailIsNeverQueued() =
        runTest {
            val harness = queued(TestMail("in"))
            harness.server.deliver(
                TestMail("draft", draft = true),
                TestMail("d", mailbox = "d"),
                TestMail("s", mailbox = "s"),
            )
            harness.prefetcher.run()
            assertEquals(setOf(MessageKey("ada", "in")), harness.jobs.keys)
        }

    @Test
    fun anImageAlreadyCachedIsNotFetchedAgain() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.runLater()
            harness.server.deliver(TestMail("m2", images = listOf("https://img.example.com/m1.png")))
            harness.prefetcher.run()
            harness.runLater()
            assertEquals(1, harness.fetcher.calls.size)
            assertEquals(QueuedState.Cached, harness.imageOf("m2"))
        }

    @Test
    fun goingDirectForgetsTheQueueAtOnce() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.behavior = harness.behavior.copy(imageRoute = ImageRoute.Direct)
            harness.prefetcher.routeChanged()
            assertEquals(emptyMap(), harness.jobs)
            assertEquals(emptyMap(), harness.stateStore.read())
            assertNull(harness.facts.read().relaySince)
            assertNull(harness.woken.last())
        }

    @Test
    fun aFailingSyncRunIsSwallowed() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.brokenLogins = true
            syncAndWait(harness)
            assertEquals(1, harness.jobs.size)
        }
}
