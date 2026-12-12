package com.otusfoss.mail.core.remoteimages.domain

import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** Where one image of a queued message stands. */
@Serializable
enum class QueuedState {
    /** Not fetched yet, or a failure that a later run may retry. */
    Waiting,

    /** Fetched and written to the cache. */
    Cached,

    /** Refused, or retried until the retry budget ran out. */
    Failed,
}

/** One image address of a queued message, with where it stands. */
@Serializable
data class QueuedImage(
    val url: String,
    val state: QueuedState = QueuedState.Waiting,
) {
    /** Leaves the address out, since it can name the recipient to the sender. */
    override fun toString(): String = "QueuedImage($state)"
}

/**
 * One message's remote images on the relay route, found at [discoveredAt]. A background run may
 * fetch its waiting [images] once [dueAt] has passed. [attempts] counts the runs that tried, the
 * first at [firstAttemptAt], and [lastFailure] is why the last one left images waiting, if it
 * did. Times are epoch milliseconds, so the stored form never depends on a date serializer.
 */
@Serializable
data class PrefetchJob(
    val loginId: String,
    val emailId: String,
    val images: List<QueuedImage>,
    val discoveredAt: Long,
    val dueAt: Long,
    val attempts: Int = 0,
    val firstAttemptAt: Long? = null,
    val lastFailure: FetchFailure? = null,
) {
    val key: MessageKey get() = MessageKey(loginId, emailId)

    /** The addresses a later run still fetches, in the job's shuffled order. */
    val waiting: List<String> get() = images.filter { it.state == QueuedState.Waiting }.map { it.url }

    /** When the next background attempt may start. */
    val due: Instant get() = Instant.fromEpochMilliseconds(dueAt)

    /** Whether a failed attempt left images waiting for a retry. */
    val retrying: Boolean get() = lastFailure != null && waiting.isNotEmpty()

    /** Whether a background run at [now] fetches this job. */
    fun isDue(now: Instant): Boolean = waiting.isNotEmpty() && due <= now

    /** Leaves the ids and addresses out of logs. */
    override fun toString(): String = "PrefetchJob(${images.size} images, attempts=$attempts)"
}

/**
 * What the reader shows for each image of this job; [cached] says whether the cache still holds an
 * address. An image the cache dropped since it was fetched counts as never queued.
 */
fun PrefetchJob.states(cached: (String) -> Boolean): Map<String, ImageState> =
    images.associate { image ->
        image.url to
            when {
                cached(image.url) -> ImageState.Cached
                image.state == QueuedState.Waiting -> ImageState.Queued
                image.state == QueuedState.Failed -> ImageState.Failed
                else -> ImageState.NotQueued
            }
    }
