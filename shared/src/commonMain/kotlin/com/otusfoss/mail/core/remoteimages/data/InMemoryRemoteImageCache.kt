package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageCache
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A [RemoteImageCache] in memory, for tests, previews, and any platform without a folder. It keeps
 * the contract's account rules, [forget] and [loginExists] included, but no byte budget.
 */
class InMemoryRemoteImageCache(
    private val loginExists: suspend (String) -> Boolean = { true },
) : RemoteImageCache {
    private val lock = Mutex()
    private val images = mutableMapOf<Pair<String, String>, CachedImage>()
    private val forgotten = mutableSetOf<String>()

    override suspend fun read(
        loginId: String,
        url: String,
    ): CachedImage? = lock.withLock { images[loginId to url] }

    override suspend fun contains(
        loginId: String,
        url: String,
    ): Boolean = lock.withLock { (loginId to url) in images }

    override suspend fun write(
        loginId: String,
        url: String,
        image: CachedImage,
    ): Boolean =
        lock.withLock {
            val kept = loginId !in forgotten && loginExists(loginId)
            if (kept) images[loginId to url] = image
            kept
        }

    override suspend fun bytes(loginId: String): Long =
        lock.withLock { images.filterKeys { it.first == loginId }.values.sumOf { it.bytes.size.toLong() } }

    override suspend fun forget(loginId: String): Boolean =
        lock.withLock {
            forgotten += loginId
            images.keys.removeAll { it.first == loginId }
            true
        }

    override suspend fun restore(loginId: String): Unit = lock.withLock { forgotten -= loginId }

    override suspend fun forgetAllBut(savedLogins: suspend () -> Collection<String>?): Boolean =
        lock.withLock {
            val saved = guarded { savedLogins() }.getOrNull()?.toSet() ?: return@withLock true
            images.keys.removeAll { it.first !in saved }
            true
        }
}
