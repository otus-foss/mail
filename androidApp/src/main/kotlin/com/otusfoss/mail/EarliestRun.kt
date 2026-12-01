package com.otusfoss.mail

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Unique one-time work [name] that runs at the earliest time asked of it. A wake during a run
 * follows that run. Otherwise the waiting run is replaced by one at the earliest time either
 * wanted, so a new time never waits out a later run's delay or a failing run's backoff, and no
 * earlier time is dropped. [request] builds the work, without its delay.
 */
internal class EarliestRun(
    private val name: String,
    private val request: () -> OneTimeWorkRequest.Builder,
) {
    /** Tags each run with its wanted time, such as `outbox-at:` and the epoch milliseconds. */
    private val atTag = "$name-at:"

    // One wake at a time, so two wakes never both read the old run and drop each other's time.
    private val wakes = Executors.newSingleThreadExecutor()

    /** Runs the work at [at], or as soon as its constraints allow. The future ends once it is queued. */
    fun wake(
        context: Context,
        at: Instant,
    ): Future<*> = wakes.submit { schedule(WorkManager.getInstance(context), at.toEpochMilliseconds()) }

    /** Cancels the waiting and running work. The future ends once it is cancelled. */
    fun cancel(context: Context): Future<*> =
        wakes.submit {
            WorkManager
                .getInstance(context)
                .cancelUniqueWork(name)
                .result
                .get()
        }

    private fun schedule(
        manager: WorkManager,
        atMillis: Long,
    ) {
        val runs =
            manager
                .getWorkInfosForUniqueWork(name)
                .get()
                .filterNot { it.state.isFinished }
        val running = runs.any { it.state == WorkInfo.State.RUNNING }
        val wanted = if (running) atMillis else minOf(atMillis, runs.minOfOrNull { it.wantedMillis() } ?: atMillis)
        val policy = if (running) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
        manager
            .enqueueUniqueWork(name, policy, run(wanted))
            .result
            .get()
    }

    private fun run(atMillis: Long) =
        request()
            .setInitialDelay(
                (atMillis - Clock.System.now().toEpochMilliseconds()).coerceAtLeast(0),
                TimeUnit.MILLISECONDS,
            ).addTag("$atTag$atMillis")
            .build()

    /** When this run should go: a blocked run at its own time, a queued one when it is next due. */
    private fun WorkInfo.wantedMillis(): Long =
        if (state == WorkInfo.State.BLOCKED) {
            tags
                .filter { it.startsWith(atTag) }
                .firstNotNullOfOrNull { it.removePrefix(atTag).toLongOrNull() }
                ?: Long.MAX_VALUE
        } else {
            nextScheduleTimeMillis
        }
}
