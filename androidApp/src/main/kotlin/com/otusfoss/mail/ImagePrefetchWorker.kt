package com.otusfoss.mail

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import java.util.concurrent.Future
import kotlin.time.Instant

/**
 * Runs the relay route's image prefetch: finds the images of new mail and fetches the messages that
 * are due, one after another. The run itself asks for the next one at the next due time, and stops
 * the work when the route goes back to direct; see docs/image-relay.md. It needs a network, never a
 * foreground service, and Android may defer it in Doze and app standby.
 */
class ImagePrefetchWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        (applicationContext as OtusMailApplication)
            .services.remoteImages.prefetcher
            .run()
        return Result.success()
    }

    companion object {
        private val runs =
            EarliestRun("image-prefetch") {
                OneTimeWorkRequestBuilder<ImagePrefetchWorker>()
                    .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            }

        /**
         * Runs the prefetch at [at], or as soon as the device has a network; an earlier time asked
         * before stays. Null cancels it. The returned future ends once the work is queued or cancelled.
         */
        fun wake(
            context: Context,
            at: Instant?,
        ): Future<*> = if (at == null) runs.cancel(context) else runs.wake(context, at)
    }
}
