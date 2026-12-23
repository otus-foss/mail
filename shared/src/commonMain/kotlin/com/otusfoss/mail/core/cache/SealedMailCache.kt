package com.otusfoss.mail.core.cache

import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.TextCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * Seals every object and value with [cipher] before [cache] keeps it, so the mail in the device's
 * database cannot be read from its file. Ids, kinds, and received times stay as they are, so the
 * database still finds and trims rows. Each text is tied to its login, kind, and id, so a row
 * copied over another does not open. A row that does not open, as after the device's key was
 * lost, reads as missing, and sync fetches it again. Opening runs on [opening], never on the
 * caller's thread, since a list reads hundreds of rows at once and its caller is often the UI.
 */
class SealedMailCache(
    private val cache: MailCache,
    private val cipher: TextCipher,
    private val opening: CoroutineContext = Dispatchers.Default,
) : MailCache {
    override suspend fun read(
        loginId: String,
        kind: CacheKind,
        ids: Collection<String>,
    ): Map<String, String> = opened(loginId, kind, cache.read(loginId, kind, ids))

    override suspend fun readAll(
        loginId: String,
        kind: CacheKind,
    ): Map<String, String> = opened(loginId, kind, cache.readAll(loginId, kind))

    /** Ids are not sealed, so nothing is opened; one of a row that does not open is listed too. */
    override suspend fun ids(
        loginId: String,
        kind: CacheKind,
    ): Set<String> = cache.ids(loginId, kind)

    override suspend fun value(
        loginId: String,
        key: String,
    ): String? =
        cache.value(loginId, key)?.let { sealed ->
            withContext(opening) { cipher.open(sealed, valueContext(loginId, key)) }
        }

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ) = cache.write(loginId) { SealedWrite(this, loginId).changes() }

    override suspend fun trim(
        kind: CacheKind,
        cutoffs: TrimCutoffs,
        spared: Map<String, SparedObject>,
    ) = cache.trim(
        kind,
        cutoffs,
        spared.mapValues { (loginId, spares) ->
            { id, sealed ->
                val opened = cipher.open(sealed, objectContext(loginId, kind, id))
                // A row the device's own key sealed may open again later, and may have a kept file.
                if (opened == null) cipher.keyLife == KeyLife.ProcessOnly else spares(id, opened)
            }
        },
    )

    override suspend fun sizes(): Map<String, Long> = cache.sizes()

    override suspend fun forget(loginId: String) = cache.forget(loginId)

    private suspend fun opened(
        loginId: String,
        kind: CacheKind,
        sealed: Map<String, String>,
    ): Map<String, String> =
        if (sealed.isEmpty()) {
            emptyMap()
        } else {
            withContext(opening) {
                sealed
                    .mapNotNull { (id, json) ->
                        // A list left while it loads stops opening its rows.
                        ensureActive()
                        cipher.open(json, objectContext(loginId, kind, id))?.let { id to it }
                    }.toMap()
            }
        }

    private inner class SealedWrite(
        private val write: CacheWrite,
        private val loginId: String,
    ) : CacheWrite {
        override fun put(
            kind: CacheKind,
            id: String,
            json: String,
            receivedMillis: Long?,
        ) = write.put(kind, id, cipher.seal(json, objectContext(loginId, kind, id)), receivedMillis)

        override fun remove(
            kind: CacheKind,
            ids: Collection<String>,
        ) = write.remove(kind, ids)

        override fun clear(kind: CacheKind) = write.clear(kind)

        override fun putValue(
            key: String,
            value: String?,
        ) = write.putValue(key, value?.let { cipher.seal(it, valueContext(loginId, key)) })
    }
}

private fun objectContext(
    loginId: String,
    kind: CacheKind,
    id: String,
) = "object/${loginId.length}:$loginId/${kind.name}/$id"

private fun valueContext(
    loginId: String,
    key: String,
) = "value/${loginId.length}:$loginId/$key"
