package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.feature.read.domain.HighlightRange
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.ContinuationInterceptor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

class PhraseReaderJobTest {
    @Test
    fun onScreenInferenceReturnsToTheSameModelDispatcherAfterYielding() =
        runBlocking {
            val scheduler = CpuScheduler(processors = 2)
            val expected = scheduler.model(WorkPriority.High)
            val reader =
                PhraseReader(scheduler) { _, minimum, percent ->
                    assertSame(expected, currentCoroutineContext()[ContinuationInterceptor])
                    yield()
                    assertSame(expected, currentCoroutineContext()[ContinuationInterceptor])
                    assertEquals(75, minimum)
                    assertEquals(5, percent)
                    emptyList()
                }
            assertEquals(listOf(emptyList<HighlightRange>()), reader.read(listOf("Studio"), 75, 5))
        }

    @Test
    fun cancellationDiscardsOldWorkAndOnlyTheLatestPageCanWait() =
        runBlocking {
            val started = CompletableDeferred<Unit>()
            val finish = CountDownLatch(1)
            val caller = Thread.currentThread()
            val seen = mutableListOf<String>()
            val reader =
                PhraseReader { input, _, _ ->
                    assertFalse(caller === Thread.currentThread())
                    seen.add(input.text)
                    if (input.text == "First") {
                        started.complete(Unit)
                        assertTrue(finish.await(3, TimeUnit.SECONDS))
                    }
                    listOf(HighlightRange(0, input.text.length))
                }
            val first = async { reader.read(listOf("First"), 0, 8) }
            withTimeout(3_000) { started.await() }
            first.cancel()
            val replaced = async(start = CoroutineStart.UNDISPATCHED) { reader.read(listOf("Second"), 0, 8) }
            val latest = async(start = CoroutineStart.UNDISPATCHED) { reader.read(listOf("Third"), 0, 8) }
            finish.countDown()
            assertEquals(listOf(listOf(HighlightRange(0, 5))), latest.await())
            first.join()
            replaced.join()
            assertTrue(first.isCancelled)
            assertTrue(replaced.isCancelled)
            assertEquals(listOf("First", "Third"), seen)
        }

    @Test
    fun firstUseAndQueueTimeCountAgainstTheSameBudget() =
        runBlocking {
            val expired = TimeSource.Monotonic.markNow() - 151.milliseconds
            val reader = PhraseReader { _, _, _ -> throw AssertionError("Started work after the deadline") }
            assertNull(reader.read(listOf("Overdue"), 0, 8, expired))
        }

    @Test
    fun anUninterruptibleResultAfterTheDeadlineIsDiscarded() =
        runBlocking {
            val reader =
                PhraseReader { _, _, _ ->
                    Thread.sleep(180)
                    listOf(HighlightRange(0, 4))
                }
            assertNull(reader.read(listOf("Late"), 0, 8))
        }
}
