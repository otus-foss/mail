package com.otusfoss.mail.feature.contacts.data

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * The first of [items] that one request can carry: at most [most], and no more bytes than the
 * server's `maxSizeRequest` (RFC 8620, section 2) or [MAX_BATCH_BYTES] allow. The first item always
 * goes, so one that is too large alone is the server's to refuse.
 */
internal suspend fun <T : JsonElement> JmapSession.fitting(
    items: Sequence<T>,
    most: Int,
): List<T> =
    withContext(Dispatchers.Default) {
        var room = minOf(maxSizeRequest ?: MAX_BATCH_BYTES, MAX_BATCH_BYTES) - ENVELOPE_BYTES
        items
            .take(most)
            .onEach { room -= it.toString().encodeToByteArray().size + ENTRY_BYTES }
            .withIndex()
            .takeWhile { (at, _) -> at == 0 || room >= 0 }
            .map { it.value }
            .toList()
    }

private val JmapSession.maxSizeRequest: Long?
    get() = capabilityObjects[JmapCapability.CORE]?.get("maxSizeRequest")?.jsonPrimitive?.longOrNull

/**
 * A request has 30 seconds to be answered, so a batch must be small enough for a slow connection:
 * this one takes 20 seconds at 10 kB/s. It holds about 250 cards without photos.
 */
private const val MAX_BATCH_BYTES = 200_000L

/** Room for what surrounds the items in a request, such as `using` and the method's other arguments. */
private const val ENVELOPE_BYTES = 1_000L

/** Room for an item's key, quotes, and comma, or for the filter around a uid. */
private const val ENTRY_BYTES = 100L
