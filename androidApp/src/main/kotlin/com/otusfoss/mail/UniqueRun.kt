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
 * Unique one-time work [name] that runs at a time a wake asks for; see [planRun]. With
 * [keepEarlier], no earlier time is dropped, so a new time never waits out a later run's delay or a
 * failing run's backoff; without, the latest wake's time counts, as when each wake already knows
 * the one right time. [request] builds the work, without its delay.
 */
internal class UniqueRun(
    private val name: String,
    private val keepEarlier: Boolean,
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

    /** A future that ends once every wake and cancel asked for before it is done. */
    fun settled(): Future<*> = wakes.submit {}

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
        val waiting = runs.minOfOrNull { it.wantedMillis() }
        val (policy, wanted) = planRun(atMillis, running, waiting, keepEarlier)
        manager
            .enqueueUniqueWork(name, policy, delayedRequest(wanted))
            .result
            .get()
    }

    private fun delayedRequest(atMillis: Long) =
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

/**
 * How a wake for [atMillis] is queued: while a run is [running], after that run, at that time.
 * Otherwise in place of the run waiting for [waitingMillis], at the earlier of both times when
 * [keepEarlier], else at [atMillis].
 */
internal fun planRun(
    atMillis: Long,
    running: Boolean,
    waitingMillis: Long?,
    keepEarlier: Boolean,
): Pair<ExistingWorkPolicy, Long> =
    when {
        running -> ExistingWorkPolicy.APPEND_OR_REPLACE to atMillis
        keepEarlier && waitingMillis != null -> ExistingWorkPolicy.REPLACE to minOf(atMillis, waitingMillis)
        else -> ExistingWorkPolicy.REPLACE to atMillis
    }
