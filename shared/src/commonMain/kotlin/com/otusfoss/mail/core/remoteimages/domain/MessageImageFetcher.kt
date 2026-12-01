package com.otusfoss.mail.core.remoteimages.domain

/**
 * Downloads the images of one message for one login through the relay, in one relay session, one
 * after another, in the order given, within `messageBytes` and [MAX_MESSAGE_IMAGES]. The caller
 * shuffles the order. Never falls back to a direct connection. Each address in the result maps to
 * what its fetch gave; an address left out was not tried, such as one past the message's budget.
 * Only cancellation throws.
 */
fun interface MessageImageFetcher {
    suspend fun fetchAll(
        loginId: String,
        urls: List<String>,
        messageBytes: Long,
    ): Map<String, ImageFetch>
}

/**
 * This fetcher one image at a time, each within what is left of [MessageImageFetcher.fetchAll]'s
 * budget, for a fetcher without a batch of its own. An image past the budget is refused.
 */
fun RemoteImageFetcher.oneByOne(): MessageImageFetcher =
    MessageImageFetcher { loginId, urls, messageBytes ->
        var left = messageBytes
        buildMap {
            for (url in urls.take(MAX_MESSAGE_IMAGES)) {
                if (left <= 0) {
                    put(url, ImageFetch.Failed(FetchFailure.Refused))
                    continue
                }
                val result = fetch(loginId, url, ImageBudget(minOf(MAX_IMAGE_BYTES, left)))
                if (result is ImageFetch.Fetched) left -= result.image.bytes.size
                put(url, result)
            }
        }
    }
