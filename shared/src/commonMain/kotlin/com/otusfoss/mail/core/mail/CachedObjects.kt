package com.otusfoss.mail.core.mail

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheWrite
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.storage.decodedOrNull
import kotlinx.serialization.KSerializer

/**
 * The cached objects of [kind] with [ids], decoded with [serializer]. An object saved by an older
 * release that no longer decodes counts as missing, so the next load fetches it again.
 */
internal suspend fun <T> MailCache.objects(
    loginId: String,
    kind: CacheKind,
    serializer: KSerializer<T>,
    ids: Collection<String>,
): Map<String, T> = read(loginId, kind, ids).decoded(serializer)

/** Every cached object of [kind] of [loginId], decoded like [objects]. */
internal suspend fun <T> MailCache.allObjects(
    loginId: String,
    kind: CacheKind,
    serializer: KSerializer<T>,
): Map<String, T> = readAll(loginId, kind).decoded(serializer)

internal fun <T> CacheWrite.putObject(
    kind: CacheKind,
    id: String,
    serializer: KSerializer<T>,
    value: T,
    receivedMillis: Long? = null,
) {
    put(kind, id, JmapJson.encodeToString(serializer, value), receivedMillis)
}

internal fun <T> Map<String, String>.decoded(serializer: KSerializer<T>): Map<String, T> =
    mapNotNull { (id, json) -> json.decodedOrNull(serializer)?.let { id to it } }.toMap()
