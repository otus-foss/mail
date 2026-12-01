package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.messages.domain.NetworkCost
import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGE_BYTES
import com.otusfoss.mail.core.remoteimages.domain.MessageImageFetcher
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageCache
import kotlin.time.Clock

/**
 * Fetches one message's images through the relay with [fetcher], keeps them in [cache], and
 * counts the bytes in [facts] while the [network] is metered. Without a fetcher or a cache the
 * relay route is unavailable: every image fails as [FetchFailure.RelayUnavailable] and nothing goes
 * to the network, never directly.
 */
class ImageDownloads(
    private val fetcher: MessageImageFetcher?,
    private val cache: RemoteImageCache?,
    private val facts: RelayFacts,
    private val network: NetworkCost,
    private val clock: Clock = Clock.System,
) {
    /** Whether the cache holds [url] for [loginId], without counting as a use. */
    suspend fun cached(
        loginId: String,
        url: String,
    ): Boolean = cache?.contains(loginId, url) == true

    /**
     * Fetches [urls] for [loginId]: null for each image now cached, else why it failed; an address
     * left out was not tried. Null as a whole when the cache refused a write because the login was
     * removed, so nothing about it is written.
     */
    suspend fun fetch(
        loginId: String,
        urls: List<String>,
    ): Map<String, FetchFailure?>? {
        val cache = cache
        return if (fetcher == null || cache == null) {
            urls.associateWith { FetchFailure.RelayUnavailable }
        } else {
            kept(loginId, fetcher.fetchAll(loginId, urls, MAX_MESSAGE_IMAGE_BYTES), cache)?.filterKeys { it in urls }
        }
    }

    /** Writes the images of [fetched] to [cache] and counts their bytes; null once a write was refused. */
    private suspend fun kept(
        loginId: String,
        fetched: Map<String, ImageFetch>,
        cache: RemoteImageCache,
    ): Map<String, FetchFailure?>? {
        var bytes = 0L
        val outcomes =
            buildMap {
                for ((url, result) in fetched) {
                    val image = (result as? ImageFetch.Fetched)?.image
                    if (image != null && !cache.write(loginId, url, image)) return null
                    bytes += image?.bytes?.size ?: 0
                    put(url, (result as? ImageFetch.Failed)?.failure)
                }
            }
        if (network.metered && bytes > 0) facts.charge(clock.now(), bytes)
        return outcomes
    }

    /** Deletes [loginId]'s images, and refuses later writes for it; false when some files stayed. */
    suspend fun forget(loginId: String): Boolean = cache?.forget(loginId) ?: true
}
