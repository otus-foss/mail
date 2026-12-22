package com.otusfoss.mail

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Future
import kotlin.time.Instant

/**
 * Brings back the mail whose reminder is due, with its notification, also with Mail closed and
 * after the phone restarts. It needs no network, since the device knows most of that mail. Android
 * may run it some minutes late in Doze and app standby; see docs/reminders.md.
 */
class ReminderWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        (applicationContext as OtusMailApplication).services.reminders.check()
        // The check asked for the next one; it must be queued before this work ends.
        withContext(Dispatchers.IO) { runs.settled().get() }
        return Result.success()
    }

    companion object {
        private val runs =
            UniqueRun("reminders", keepEarlier = false) { OneTimeWorkRequestBuilder<ReminderWorker>() }

        /** Checks the reminders at [at], in place of the time asked before, since each change knows the next one. */
        fun wake(
            context: Context,
            at: Instant,
        ): Future<*> = runs.wake(context, at)
    }
}
