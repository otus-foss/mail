package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.METERED_DAILY_BYTES
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PREFETCH_JITTER_MAX
import com.otusfoss.mail.core.remoteimages.domain.PREFETCH_JITTER_MIN
import com.otusfoss.mail.core.remoteimages.domain.QueuedState
import com.otusfoss.mail.core.settings.domain.ImageRoute
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class PrefetchRunTest {
    @Test
    fun onlyDueJobsAreFetchedOneMessageAtATime() =
        runTest {
            val harness = queued(TestMail("m1"), TestMail("m2"))
            val (first, second) = harness.jobs.values.sortedBy { it.dueAt }
            harness.clock.now = first.due
            harness.prefetcher.run()
            assertEquals(listOf(first.waiting), harness.fetcher.calls)
            harness.clock.now = second.due
            harness.prefetcher.run()
            assertEquals(listOf(first.waiting, second.waiting), harness.fetcher.calls)
            assertTrue(harness.jobs.values.all { job -> job.images.all { it.state == QueuedState.Cached } })
            assertNull(harness.prefetcher.run())
        }

    @Test
    fun tokensAreToppedUpOnlyBeforeDueFetches() =
        runTest {
            val harness = queued(TestMail("m1"))
            assertEquals(0, harness.refills)
            harness.runLater()
            assertEquals(1, harness.refills)
        }

    @Test
    fun aFinishedSyncNeverFetchesAndDelaysOverdueJobs() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.clock.now = harness.job("m1").due + 1.hours
            syncAndWait(harness)
            assertEquals(emptyList(), harness.fetcher.calls)
            assertEquals(0, harness.refills)
            val due = harness.job("m1").due
            assertTrue(due >= harness.clock.now + PREFETCH_JITTER_MIN && due <= harness.clock.now + PREFETCH_JITTER_MAX)
        }

    @Test
    fun transientFailuresRetryTwiceThenFail() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.fetcher.answer = { ImageFetch.Failed(FetchFailure.Transient) }
            repeat(5) { harness.runLater() }
            assertEquals(3, harness.fetcher.calls.size)
            val job = harness.jobs.getValue(MessageKey("ada", "m1"))
            assertEquals(QueuedState.Failed, job.images.single().state)
            assertEquals(3, job.attempts)
        }

    @Test
    fun aRefusedImageIsNeverRetried() =
        runTest {
            val harness = queued(TestMail("m1", images = listOf("https://a.example/1.png", "https://b.example/2.png")))
            harness.fetcher.answer = { url ->
                if ("a.example" in
                    url
                ) {
                    ImageFetch.Failed(FetchFailure.Refused)
                } else {
                    ImageFetch.Failed(FetchFailure.RelayUnavailable)
                }
            }
            harness.runLater()
            harness.runLater()
            assertEquals(listOf(listOf("https://b.example/2.png")), harness.fetcher.calls.drop(1))
        }

    @Test
    fun aMeteredNetworkStopsAtTheDailyBudget() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.network.metered = true
            harness.facts.charge(harness.clock.now, METERED_DAILY_BYTES - 1024)
            harness.runLater()
            assertEquals(emptyList(), harness.fetcher.calls)
            harness.network.metered = false
            harness.prefetcher.run()
            assertEquals(1, harness.fetcher.calls.size)
        }

    @Test
    fun meteredBytesAreCountedAndANewDayStartsAgain() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.network.metered = true
            harness.runLater()
            assertEquals(
                METERED_DAILY_BYTES - TEST_IMAGE_BYTES,
                harness.facts.read().meteredLeft(harness.clock.now),
            )
            assertEquals(METERED_DAILY_BYTES, harness.facts.read().meteredLeft(harness.clock.now + 1.days))
        }

    @Test
    fun dataSaverWaits() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.network.dataSaver = true
            harness.server.deliver(TestMail("m2"))
            val next = harness.runLaterAndReturn()
            assertEquals(emptyList(), harness.fetcher.calls)
            assertEquals(setOf(MessageKey("ada", "m1")), harness.jobs.keys)
            assertEquals(harness.clock.now + 60.minutes, next)
        }

    @Test
    fun removingTheAccountDropsItsJobsStateAndImages() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.runLater()
            harness.prefetcher.forget("ada")
            assertEquals(emptyMap(), harness.jobs)
            assertEquals(emptyMap(), harness.stateStore.read())
            assertEquals(emptyMap(), harness.cache.images)
        }

    @Test
    fun aRunThatRacesTheRemovalDoesNotBringItBack() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.fetcher.during = {
                harness.logins.remove("ada")
                harness.prefetcher.forget("ada")
            }
            harness.runLater()
            assertEquals(1, harness.fetcher.calls.size)
            assertEquals(emptyMap(), harness.jobs)
            assertEquals(emptyMap(), harness.cache.images)
        }

    @Test
    fun goingBackToDirectForgetsTheQueueAndStopsTheWork() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.behavior = harness.behavior.copy(imageRoute = ImageRoute.Direct)
            assertNull(harness.prefetcher.run())
            assertEquals(emptyMap(), harness.jobs)
            assertEquals(emptyMap(), harness.stateStore.read())
            assertNull(harness.facts.read().relaySince)
            assertNull(harness.woken.last())
            assertFalse(harness.rows.exists)
        }

    @Test
    fun theDirectRouteNeverOpensTheJobsDatabase() =
        runTest {
            val harness = PrefetchHarness(PrefetchServer(), this)
            harness.behavior = harness.behavior.copy(imageRoute = ImageRoute.Direct)
            harness.server.deliver(TestMail("m1"))

            harness.prefetcher.run()
            harness.prefetcher.discover()
            harness.prefetcher.routeChanged()
            harness.prefetcher.forget("ada")

            assertEquals(0, harness.rows.opens)
        }

    @Test
    fun oldJobsGo() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.network.dataSaver = true
            harness.clock.now += 8.days
            harness.prefetcher.run()
            assertEquals(emptyMap(), harness.jobs)
        }

    private suspend fun PrefetchHarness.runLaterAndReturn() =
        run {
            clock.now = jobs.values.maxOf { it.due }
            prefetcher.run()
        }
}
