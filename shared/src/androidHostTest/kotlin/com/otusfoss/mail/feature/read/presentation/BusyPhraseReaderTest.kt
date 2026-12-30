package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.feature.read.domain.HighlightRange
import com.otusfoss.mail.feature.read.domain.highlightBody
import com.otusfoss.mail.feature.read.domain.highlightPhrases
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BusyPhraseReaderTest {
    private val scheduler = CpuScheduler(processors = 8)
    private val selected = CopyOnWriteArrayList<String>()
    private val reader =
        PhraseReader(scheduler) { body, minimum, percent ->
            selected.add(body.text.substringBefore('\n'))
            highlightPhrases(body, minimum, percent)
        }

    private fun message(number: Int) =
        listOf("Studio $number.\nPlease send the invoice by Friday.\n" + "oak ".repeat(145))

    private fun expected(number: Int): List<List<HighlightRange>> {
        val start = "Studio $number.\n".length
        return listOf(listOf(HighlightRange(start, start + "Please send the invoice by Friday.".length)))
    }

    @Test
    fun expiredPagesNeverRunAndTheNextPageRecovers() =
        runBlocking {
            whileBusy { release ->
                val pages = changePages()
                delay(200)
                release()
                pages.joinAll()
                assertTrue(pages.dropLast(1).all { it.isCancelled })
                assertNull(pages.last().await())
                assertTrue(selected.isEmpty())
            }
            assertEquals(expected(100), reader.read(message(100), 150, 8))
            assertEquals(listOf("Studio 100."), selected.toList())
        }

    @Test
    fun onlyTheLastPageCanStartWhenTheSlotOpensInTime() =
        runBlocking {
            whileBusy { release ->
                val pages = changePages()
                assertTrue(selected.isEmpty())
                release()
                pages.joinAll()
                assertTrue(pages.dropLast(1).all { it.isCancelled })
                assertEquals(expected(24), pages.last().await())
                assertEquals(listOf("Studio 24."), selected.toList())
            }
        }

    private fun CoroutineScope.changePages() =
        (1..24).map { number ->
            async(start = CoroutineStart.UNDISPATCHED) { reader.read(message(number), 150, 8) }
                .also { if (number == 1) it.cancel() }
        }

    private suspend fun whileBusy(check: suspend CoroutineScope.(release: () -> Unit) -> Unit) {
        // Class loading alone can exhaust the first deadline on a busy test host.
        // Check the fixture once before measuring how the queue handles page changes.
        val input = checkNotNull(message(0).highlightBody())
        assertEquals(expected(0).single(), highlightPhrases(input, minimumWords = 150, densityPercent = 8))
        scheduler.eased {
            coroutineScope {
                val started = CompletableDeferred<Unit>()
                val finish = CountDownLatch(1)
                val blocker =
                    async(scheduler.model(WorkPriority.Low)) {
                        // A suspending wait would give the scheduler its slot back.
                        started.complete(Unit)
                        assertTrue(finish.await(5, TimeUnit.SECONDS))
                    }
                try {
                    withTimeout(3_000) { started.await() }
                    check(finish::countDown)
                } finally {
                    finish.countDown()
                    blocker.await()
                }
            }
        }
    }
}
