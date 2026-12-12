package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGES
import com.otusfoss.mail.core.remoteimages.domain.MessageImages
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.states
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.domain.usesRelay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

/**
 * The relay route's images as the reader sees them, read from the [queue] and the cache that
 * [downloads] keeps. Observing reads only: it never starts, speeds up, or retries a fetch, and it
 * emits again whenever the queue is written, such as when a background job finishes.
 */
class QueuedMessageImages(
    private val queue: PrefetchQueue,
    private val downloads: ImageDownloads,
    private val settings: () -> ReadBehavior,
    private val clock: Clock = Clock.System,
) : MessageImages {
    /**
     * Each queued image of [message] with its state. A message never queued gives an empty map,
     * which the reader shows as [ImageState.NotQueued].
     */
    override fun states(message: MessageKey): Flow<Map<String, ImageState>> =
        queue.version
            .map { stateOf(message) }
            .distinctUntilChanged()

    override fun retrying(message: MessageKey): Flow<Boolean> =
        queue.version
            .map { queue.jobs()[message]?.retrying == true }
            .distinctUntilChanged()

    private suspend fun stateOf(message: MessageKey): Map<String, ImageState> {
        val job = queue.jobs()[message] ?: return emptyMap()
        val cached =
            job.images
                .map { it.url }
                .filter { downloads.cached(message.loginId, it) }
                .toSet()
        return job.states { it in cached }
    }

    /**
     * Fetches [urls] of [message] at once through the relay, because the user asked: no jitter and
     * no wait for a due time. Only `https` addresses, at most [MAX_MESSAGE_IMAGES], within the
     * message's byte limit; bytes on a metered network count against the day's budget. With the
     * direct route it does nothing, since the message view loads the images itself then.
     */
    override suspend fun loadNow(
        message: MessageKey,
        urls: List<String>,
    ) {
        val wanted =
            urls
                .filter { it.startsWith("https://", ignoreCase = true) }
                .distinct()
                .take(MAX_MESSAGE_IMAGES)
        if (!settings().imageRoute.usesRelay || wanted.isEmpty()) return
        val outcomes = downloads.fetch(message.loginId, wanted) ?: return
        queue.loaded(message, outcomes, clock.now())
    }
}
