package com.otusfoss.mail

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Future
import kotlin.time.Instant

/**
 * Brings back the mail whose reminder is due, with its notification, also with Mail closed and
 * after the phone restarts. It needs no network, since the device knows most of that mail. An alarm
 * starts it on time, and the queued work covers for an alarm that a restart cleared; see
 * docs/reminders.md.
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

    override suspend fun getForegroundInfo(): ForegroundInfo = MailNotifications(applicationContext).backgroundWork()

    companion object {
        private const val NOW = "reminders-now"

        private val runs =
            UniqueRun("reminders", keepEarlier = false) { OneTimeWorkRequestBuilder<ReminderWorker>() }

        /** Checks the reminders at [at], in place of the time asked before, since each change knows the next one. */
        fun wake(
            context: Context,
            at: Instant,
        ): Future<*> {
            context.setReminderAlarm(at)
            return runs.wake(context, at)
        }

        /** Checks at once. Android holds back queued work without a network need, but not expedited work. */
        fun runNow(context: Context) {
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(
                    NOW,
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    OneTimeWorkRequestBuilder<ReminderWorker>()
                        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                        .build(),
                )
        }
    }
}
