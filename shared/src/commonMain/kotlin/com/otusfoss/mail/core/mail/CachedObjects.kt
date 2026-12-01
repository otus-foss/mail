package com.otusfoss.mail.core.mail

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheWrite
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.storage.decodedOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer

/**
 * The cached objects of [kind] with [ids], decoded with [serializer]. An object saved by an older
 * release that no longer decodes counts as missing, so the next load fetches it again. Decoding
 * runs off the caller's thread, which is often the UI's, since a list reads hundreds of objects.
 */
internal suspend fun <T> MailCache.objects(
    loginId: String,
    kind: CacheKind,
    serializer: KSerializer<T>,
    ids: Collection<String>,
): Map<String, T> = read(loginId, kind, ids).decodedInBackground(serializer)

/** Every cached object of [kind] of [loginId], decoded like [objects]. */
internal suspend fun <T> MailCache.allObjects(
    loginId: String,
    kind: CacheKind,
    serializer: KSerializer<T>,
): Map<String, T> = readAll(loginId, kind).decodedInBackground(serializer)

internal fun <T> CacheWrite.putObject(
    kind: CacheKind,
    id: String,
    serializer: KSerializer<T>,
    value: T,
    receivedMillis: Long? = null,
) {
    put(kind, id, JmapJson.encodeToString(serializer, value), receivedMillis)
}

/**
 * Each object decoded with [serializer], leaving out those that no longer decode. It runs off the
 * caller's thread and stops once the caller no longer waits for it.
 */
internal suspend fun <T> Map<String, String>.decodedInBackground(serializer: KSerializer<T>): Map<String, T> =
    if (isEmpty()) {
        emptyMap()
    } else {
        withContext(Dispatchers.Default) {
            mapNotNull { (id, json) ->
                ensureActive()
                json.decodedOrNull(serializer)?.let { id to it }
            }.toMap()
        }
    }

internal fun <T> Map<String, String>.decoded(serializer: KSerializer<T>): Map<String, T> =
    mapNotNull { (id, json) -> json.decodedOrNull(serializer)?.let { id to it } }.toMap()
