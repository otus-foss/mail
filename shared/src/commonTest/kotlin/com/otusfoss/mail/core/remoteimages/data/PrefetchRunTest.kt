package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.METERED_DAILY_BYTES
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.QueuedState
import com.otusfoss.mail.core.settings.domain.ImageRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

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
            assertNull(harness.woken.last())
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
    fun aFinishedSyncFetchesOnlyWhatIsDue() =
        runTest {
            val harness = queued(TestMail("m1"))
            harness.syncAndWait()
            assertEquals(emptyList(), harness.fetcher.calls)
            harness.clock.now =
                harness.jobs.values
                    .single()
                    .due
            harness.syncAndWait()
            assertEquals(1, harness.fetcher.calls.size)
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

    /** A started harness that has found [mail], none of it due yet. */
    private suspend fun TestScope.queued(vararg mail: TestMail): PrefetchHarness {
        val harness = PrefetchHarness(PrefetchServer(), backgroundScope)
        harness.start()
        harness.server.deliver(*mail)
        harness.prefetcher.run()
        assertEquals(mail.size, harness.jobs.size)
        return harness
    }

    /** Reports a finished sync and waits, in real time, until the run it started asks for the next. */
    private suspend fun PrefetchHarness.syncAndWait() {
        val before = woken.size
        prefetcher.syncFinished()
        withContext(Dispatchers.Default) { withTimeout(10.seconds) { while (woken.size == before) delay(5) } }
    }

    private suspend fun PrefetchHarness.runLaterAndReturn() =
        run {
            clock.now = jobs.values.maxOf { it.due }
            prefetcher.run()
        }
}
