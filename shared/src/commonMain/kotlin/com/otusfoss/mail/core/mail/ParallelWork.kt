package com.otusfoss.mail.core.mail

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * [transform] of each item, in order, leaving out nulls. It runs on [context], in chunks that share
 * its threads, since a list opens, decodes, and maps hundreds of emails and each stands alone.
 * It stops once the caller no longer waits for it.
 */
internal suspend fun <T, R : Any> Iterable<T>.mapInParallel(
    context: CoroutineContext,
    transform: (T) -> R?,
): List<R> =
    withContext(context) {
        val items = toList()
        items
            .chunked(maxOf(CHUNK, items.size / MOST_CHUNKS + 1))
            .map { chunk ->
                async {
                    chunk.mapNotNull {
                        ensureActive()
                        transform(it)
                    }
                }
            }.awaitAll()
            .flatten()
    }

/** Small enough to spread a page of 50 rows, large enough that starting a chunk costs little beside its work. */
private const val CHUNK = 25

/** Reading everything kept of an account is thousands of items, which must not line up as hundreds of chunks. */
private const val MOST_CHUNKS = 32
