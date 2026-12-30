package com.otusfoss.mail

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Operation
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Future
import kotlin.time.Instant

/**
 * Runs the relay route's image prefetch: finds the images of new mail and fetches the messages that
 * are due, one after another. A run [discover] queued after a new-mail check only finds new mail;
 * only the scheduled run at the next due time fetches. Each run asks for the next one, and the work
 * stops when the route goes back to direct; see docs/image-relay.md. It needs a network, never a
 * foreground service, and Android may defer it in Doze and app standby.
 */
class ImagePrefetchWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val prefetcher = (applicationContext as OtusMailApplication).services.remoteImages.prefetcher
        // It reads and scans the HTML of new mail, which is work done ahead.
        withContext(CpuScheduler.shared.on(WorkPriority.Low)) {
            if (inputData.getBoolean(DISCOVER, false)) prefetcher.discover() else prefetcher.run()
        }
        // The run asked for the next one; it must be queued before this work ends.
        withContext(Dispatchers.IO) { runs.settled().get() }
        return Result.success()
    }

    companion object {
        private const val DISCOVER = "discover"
        private const val DISCOVERY = "image-discovery"

        private val runs =
            UniqueRun("image-prefetch", keepEarlier = false) {
                OneTimeWorkRequestBuilder<ImagePrefetchWorker>()
                    .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            }

        /**
         * Runs the prefetch at [at], or as soon as the device has a network, in place of the time
         * asked before, since each run knows the next due time. During a run, the next run follows
         * it. Null, once the route went back to direct, cancels it. The returned future ends once the
         * work is queued or cancelled.
         */
        fun wake(
            context: Context,
            at: Instant?,
        ): Future<*> = if (at == null) runs.cancel(context) else runs.wake(context, at)

        /**
         * Finds the images of new mail once the device has a network, without fetching any; a
         * request during a run follows it.
         */
        fun discover(context: Context): Operation =
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(
                    DISCOVERY,
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    OneTimeWorkRequestBuilder<ImagePrefetchWorker>()
                        .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                        .setInputData(workDataOf(DISCOVER to true))
                        .build(),
                )
    }
}
