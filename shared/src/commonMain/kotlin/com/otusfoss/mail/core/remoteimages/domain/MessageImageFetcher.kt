package com.otusfoss.mail.core.remoteimages.domain

/**
 * Downloads the images of one message for one login through the relay, in one relay session, one
 * after another, in the order given, within `messageBytes` and [MAX_MESSAGE_IMAGES]. The caller
 * shuffles the order. Never falls back to a direct connection. Every distinct address in the result
 * maps to what its fetch gave; one past the message's budget or image limit is
 * [FetchFailure.Refused]. [progress] hears every byte read and each image as it finishes, so a fetch
 * cut short still keeps and counts what it got. Only cancellation throws.
 */
fun interface MessageImageFetcher {
    suspend fun fetchAll(
        loginId: String,
        urls: List<String>,
        messageBytes: Long,
        progress: FetchProgress,
    ): Map<String, ImageFetch>
}

/** Hears one message's fetch as it goes. */
interface FetchProgress {
    /** [bytes] more were read from the network, whether or not their image is kept. */
    fun read(bytes: Long) = Unit

    /** The image [url] finished with [result], before the next one starts. */
    suspend fun finished(
        url: String,
        result: ImageFetch,
    ) = Unit

    /** A listener that hears nothing. */
    object None : FetchProgress
}
