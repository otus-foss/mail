package com.otusfoss.mail

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import kotlin.time.Instant

/**
 * Sends what the outbox keeps once the network is back, such as a message the device held for
 * Undo when the app closed, or one whose send lost its connection, and the marks and moves that
 * wait for the server.
 */
class OutboxWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val waiting = (applicationContext as OtusMailApplication).services.resumeOutbox()
        return if (waiting) Result.retry() else Result.success()
    }

    companion object {
        private const val FIRST_RETRY_SECONDS = 30L

        private val runs =
            UniqueRun("outbox", keepEarlier = true) {
                OneTimeWorkRequestBuilder<OutboxWorker>()
                    .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, FIRST_RETRY_SECONDS, TimeUnit.SECONDS)
            }

        /**
         * Runs the outbox at [at], or as soon as the network allows. A wake during a run follows
         * that run, as the run's own wakes do. Otherwise the waiting run is replaced by one at the
         * earliest time either wanted, so a new time never waits out a failing run's backoff, and
         * no earlier time is dropped. The returned future ends once the run is queued.
         */
        fun wake(
            context: Context,
            at: Instant,
        ): Future<*> = runs.wake(context, at)
    }
}
