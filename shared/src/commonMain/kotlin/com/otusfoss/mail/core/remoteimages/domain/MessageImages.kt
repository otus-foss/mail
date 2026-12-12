package com.otusfoss.mail.core.remoteimages.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Where one remote image of a message stands on the relay route. */
enum class ImageState {
    /** Waiting for a background fetch; the reader shows a waiting placeholder. */
    Queued,

    /** Kept on the device; the reader shows it from the cache. */
    Cached,

    /** Gave up, or refused; the reader shows a failed placeholder. */
    Failed,

    /** Never queued, such as mail that arrived before the relay was turned on. */
    NotQueued,
}

/** Identifies one message of one login. */
data class MessageKey(
    val loginId: String,
    val emailId: String,
)

/**
 * The relay route's images of each message, as the reader sees them. Observing never starts, speeds
 * up, or retries a fetch; only sync does, and [loadNow] when the user asks.
 */
interface MessageImages {
    /** Each image address of [message] with its state, updated when a background fetch finishes. */
    fun states(message: MessageKey): Flow<Map<String, ImageState>>

    /**
     * Fetches [urls] of [message] now through the relay, because the user asked; the sender can see
     * the time of this request. Never falls back to a direct fetch.
     */
    suspend fun loadNow(
        message: MessageKey,
        urls: List<String>,
    )

    /**
     * Whether a background attempt for [message] failed and its [ImageState.Queued] images wait for
     * a retry, such as while the relay cannot be reached, so the reader can say so.
     */
    fun retrying(message: MessageKey): Flow<Boolean> = flowOf(false)
}
