package com.otusfoss.mail

import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.feature.notifications.data.ApplePushPlatform
import com.otusfoss.mail.feature.notifications.data.ApplePushRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * The Swift lifecycle's entry. Background refresh also runs the relay route's image prefetch, beside
 * the push renewal and within the same time, and the task's expiration stops both.
 */
class IosPushRuntime(
    platform: ApplePushPlatform,
    baseUrl: String,
) : ApplePushRuntime<MailServices>(platform, baseUrl, ::iosMailServices) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var images: Job? = null

    /**
     * Renews push and fetches the images that are due, at once, each for at most [BACKGROUND_TIME],
     * well inside the 30 seconds iOS gives a refresh task. [completion] waits for both.
     */
    override fun refresh(completion: (Boolean) -> Unit) {
        images?.cancel()
        val prefetcher = services.remoteImages.prefetcher
        // Off the main thread: a run reads and scans the HTML of new mail.
        val low = CpuScheduler.shared.on(WorkPriority.Low)
        val prefetch = scope.launch(low) { withTimeoutOrNull(BACKGROUND_TIME) { prefetcher.run() } }
        images = prefetch
        super.refresh { success ->
            scope.launch {
                prefetch.join()
                completion(success)
            }
        }
    }

    /** Leaving the foreground, or the refresh task expiring, also stops a background prefetch. */
    override fun pause() {
        super.pause()
        images?.cancel()
    }

    private companion object {
        val BACKGROUND_TIME = 25.seconds
    }
}
