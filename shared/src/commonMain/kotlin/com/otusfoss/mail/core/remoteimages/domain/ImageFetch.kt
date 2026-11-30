package com.otusfoss.mail.core.remoteimages.domain

/** The image formats the relay route accepts, told apart by their first bytes, never by headers. */
enum class ImageType(
    val mediaType: String,
) {
    Jpeg("image/jpeg"),
    Png("image/png"),
    Gif("image/gif"),
    WebP("image/webp"),
    Avif("image/avif"),
}

/** An image kept on the device, with its sniffed [type]. */
class CachedImage(
    val bytes: ByteArray,
    val type: ImageType,
)

/** What one fetch of a remote image gave. */
sealed interface ImageFetch {
    class Fetched(
        val image: CachedImage,
    ) : ImageFetch

    data class Failed(
        val failure: FetchFailure,
    ) : ImageFetch
}

/**
 * Why a fetch failed, which decides whether a later sync tries again. [Transient] and
 * [RelayUnavailable] may be retried within the retry budget; [Refused] never is.
 */
enum class FetchFailure {
    /** The image host timed out, reset, or answered 5xx or 429. */
    Transient,

    /** The relay could not be reached, refused the token, or was out of tokens. */
    RelayUnavailable,

    /**
     * The address or the answer broke a rule: not `https` on port 443, a refused destination, too
     * many redirects, a 4xx, too large, too many pixels, or not an accepted image type.
     */
    Refused,
}

/** Limits of one fetch, so a sender cannot fill memory or the disk. */
data class ImageBudget(
    val maxBytes: Long = MAX_IMAGE_BYTES,
)

/**
 * Downloads one remote image for one login, through the relay the route names. Never reads or
 * writes cookies, never sends a Referer, and never falls back to a direct connection. Returns
 * [ImageFetch.Failed] for every failure; only cancellation throws.
 */
interface RemoteImageFetcher {
    suspend fun fetch(
        loginId: String,
        url: String,
        budget: ImageBudget = ImageBudget(),
    ): ImageFetch
}

/** Per image, per message, and image count limits, the same as inline `cid:` images. */
const val MAX_IMAGE_BYTES: Long = 5L * 1024 * 1024
const val MAX_MESSAGE_IMAGE_BYTES: Long = 8L * 1024 * 1024
const val MAX_MESSAGE_IMAGES: Int = 32

/** The most pixels an accepted image may declare, checked before anything decodes it. */
const val MAX_IMAGE_PIXELS: Long = 50_000_000
