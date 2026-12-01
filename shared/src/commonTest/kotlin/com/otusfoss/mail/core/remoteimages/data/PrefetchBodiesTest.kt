package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PrefetchBodiesTest {
    @Test
    fun bodiesReadFromAnswersWithOnlyTheAskedProperties() =
        runTest {
            val harness = queued()
            harness.server.deliver(TestMail("m1"))
            harness.prefetcher.run()
            assertEquals(listOf("https://img.example.com/m1.png"), harness.job("m1").waiting)
        }

    @Test
    fun oneBodyThatDoesNotReadIsPassedOver() =
        runTest {
            val harness = queued()
            harness.server.unreadableBodies = setOf("bad")
            harness.server.deliver(TestMail("bad"), TestMail("good"))
            harness.prefetcher.run()
            assertEquals(setOf(MessageKey("ada", "good")), harness.jobs.keys)
            assertEquals("e3", harness.stateStore.read().getValue("ada"))
        }

    @Test
    fun noBodyReadingKeepsTheStateForTheNextRun() =
        runTest {
            val harness = queued()
            harness.server.unreadableBodies = setOf("m1", "m2")
            harness.server.deliver(TestMail("m1"), TestMail("m2"))
            val before = harness.stateStore.read().getValue("ada")
            harness.prefetcher.run()
            assertEquals(before, harness.stateStore.read().getValue("ada"))
            assertEquals(emptyMap(), harness.jobs)
            harness.server.unreadableBodies = emptySet()
            harness.server.deliver(TestMail("m1"), TestMail("m2"))
            harness.prefetcher.run()
            assertEquals(2, harness.jobs.size)
        }

    @Test
    fun bodiesThatNeverReadStopHoldingDiscoveryUp() =
        runTest {
            val harness = queued()
            harness.server.unreadableBodies = setOf("m1")
            repeat(3) {
                harness.server.deliver(TestMail("m1"))
                harness.prefetcher.run()
            }
            harness.server.deliver(TestMail("m2"))
            harness.prefetcher.run()
            assertEquals(setOf(MessageKey("ada", "m2")), harness.jobs.keys)
        }

    @Test
    fun aFailedAttemptWithARetryLeftSaysSo() =
        runTest {
            val harness = queued(TestMail("m1"))
            val key = MessageKey("ada", "m1")
            assertFalse(harness.images.retrying(key).first())
            harness.fetcher.answer = { ImageFetch.Failed(FetchFailure.RelayUnavailable) }
            harness.runLater()
            assertTrue(harness.images.retrying(key).first())
            harness.fetcher.answer = { RecordingFetcher.fetched() }
            harness.runLater()
            assertFalse(harness.images.retrying(key).first())
        }
}
