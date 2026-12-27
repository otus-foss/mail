package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.messages.domain.NetworkCost
import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.FetchProgress
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGE_BYTES
import com.otusfoss.mail.core.remoteimages.domain.MessageImageFetcher
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageCache
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/**
 * Fetches one message's images through the relay with [fetcher], keeps each in [cache] as it
 * finishes, and counts every byte read in [facts] while the [network] is metered, also for images
 * that failed or a fetch cut short. Images the cache already holds are not fetched again. Without a
 * fetcher or a cache the relay route is unavailable: every image fails as
 * [FetchFailure.RelayUnavailable] and nothing goes to the network, never directly. [loginSaved]
 * tells a write the cache refused because the login was removed from one that failed otherwise.
 */
class ImageDownloads(
    private val fetcher: MessageImageFetcher?,
    private val cache: RemoteImageCache?,
    private val facts: RelayFacts,
    private val network: NetworkCost,
    private val loginSaved: suspend (String) -> Boolean,
    private val clock: Clock = Clock.System,
) {
    /** Whether the cache holds [url] for [loginId], without counting as a use. */
    suspend fun cached(
        loginId: String,
        url: String,
    ): Boolean = cache?.contains(loginId, url) == true

    /**
     * Fetches [urls] for [loginId]: null for each image now cached, else why it failed; an address
     * left out was not tried. A write the cache failed counts as [FetchFailure.Transient], so it is
     * retried within the retry budget. Null as a whole when the login was removed, so nothing about
     * it is written.
     */
    suspend fun fetch(
        loginId: String,
        urls: List<String>,
    ): Map<String, FetchFailure?>? {
        val cache = cache
        if (fetcher == null || cache == null) return urls.associateWith { FetchFailure.RelayUnavailable }
        val held = urls.filter { cache.contains(loginId, it) }.toSet()
        val keeper = Keeper(loginId, cache)
        try {
            val wanted = urls.filterNot { it in held }
            val fetched =
                if (wanted.isEmpty()) {
                    emptyMap()
                } else {
                    fetcher.fetchAll(
                        loginId,
                        wanted,
                        MAX_MESSAGE_IMAGE_BYTES,
                        keeper,
                    )
                }
            fetched.forEach { (url, result) -> keeper.finished(url, result) }
            return if (keeper.removed) null else held.associateWith { null } + keeper.outcomes.filterKeys { it in urls }
        } finally {
            withContext(NonCancellable) { charge(keeper.bytes) }
        }
    }

    private suspend fun charge(bytes: Long) {
        if (network.metered && bytes > 0) facts.charge(clock.now(), bytes)
    }

    /** Deletes [loginId]'s images, and refuses later writes for it; false when some files stayed. */
    suspend fun forget(loginId: String): Boolean = cache?.forget(loginId) ?: true

    suspend fun restore(loginId: String) {
        cache?.restore(loginId)
    }

    /** Writes each image of one fetch as it finishes, once, and counts the bytes read. */
    private inner class Keeper(
        private val loginId: String,
        private val cache: RemoteImageCache,
    ) : FetchProgress {
        val outcomes = mutableMapOf<String, FetchFailure?>()
        var bytes = 0L
            private set
        var removed = false
            private set

        override fun read(bytes: Long) {
            this.bytes += bytes
        }

        override suspend fun finished(
            url: String,
            result: ImageFetch,
        ) {
            if (removed || url in outcomes) return
            outcomes[url] =
                when (result) {
                    is ImageFetch.Failed -> result.failure
                    is ImageFetch.Fetched -> kept(url, result)
                }
        }

        /** Null once [result] is written; transient when the cache failed the write; removal stops the rest. */
        private suspend fun kept(
            url: String,
            result: ImageFetch.Fetched,
        ): FetchFailure? {
            if (cache.write(loginId, url, result.image)) return null
            removed = !loginSaved(loginId)
            return FetchFailure.Transient
        }
    }
}
