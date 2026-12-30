package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.feature.read.domain.HighlightBody
import com.otusfoss.mail.feature.read.domain.HighlightRange
import com.otusfoss.mail.feature.read.domain.byChunk
import com.otusfoss.mail.feature.read.domain.highlightBody
import com.otusfoss.mail.feature.read.domain.highlightPhrases
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** A selector may finish after cancellation. Keep its slot until it actually returns. */
internal class PhraseReader(
    private val scheduler: CpuScheduler = CpuScheduler.shared,
    private val select: suspend (HighlightBody, Int, Int) -> List<HighlightRange> = ::highlightPhrases,
) {
    private val running = Mutex()
    private val waiting = MutableStateFlow<Job?>(null)

    suspend fun read(
        chunks: List<String>,
        minimumWords: Int,
        densityPercent: Int,
        start: TimeMark = TimeSource.Monotonic.markNow(),
        protectedRanges: List<HighlightRange> = emptyList(),
    ): List<List<HighlightRange>>? {
        val result =
            withTimeoutOrNull(DEADLINE - start.elapsedNow()) {
                val ticket = currentCoroutineContext().job
                waiting.getAndUpdate { ticket }?.cancel()
                try {
                    running.withLock {
                        waiting.compareAndSet(ticket, null)
                        withContext(scheduler.model(WorkPriority.High)) {
                            if (start.elapsedNow() >= DEADLINE) return@withContext null
                            val body = chunks.highlightBody() ?: return@withContext null
                            ensureActive()
                            if (start.elapsedNow() >= DEADLINE) return@withContext null
                            val input =
                                if (protectedRanges.isEmpty()) {
                                    body
                                } else {
                                    body.copy(
                                        links =
                                            body.links + protectedRanges,
                                    )
                                }
                            val ranges = safelySelect(input, minimumWords, densityPercent) ?: return@withContext null
                            ensureActive()
                            input.byChunk(chunks, ranges)
                        }
                    }
                } finally {
                    waiting.compareAndSet(ticket, null)
                }
            }
        currentCoroutineContext().ensureActive()
        return result?.takeIf { start.elapsedNow() < DEADLINE }
    }

    private suspend fun safelySelect(
        body: HighlightBody,
        minimumWords: Int,
        densityPercent: Int,
    ): List<HighlightRange>? =
        try {
            select(body, minimumWords, densityPercent)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
}

private val DEADLINE = 150.milliseconds
