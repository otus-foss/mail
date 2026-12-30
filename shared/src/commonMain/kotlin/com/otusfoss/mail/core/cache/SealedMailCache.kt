package com.otusfoss.mail.core.cache

import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.mail.core.mail.mapInParallel
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * Seals every object and value with [cipher] before [cache] keeps it, so the mail in the device's
 * database cannot be read from its file. Ids, kinds, and received times stay as they are, so the
 * database still finds and trims rows. Each text is tied to its login, kind, and id, so a row
 * copied over another does not open. A row that does not open, as after the device's key was
 * lost, reads as missing, and sync fetches it again. The cipher runs on [opening], never on the
 * caller's thread, since a list reads hundreds of rows at once and its caller is often the UI. Without
 * [opening] it keeps the place its caller has in the app's CPU work, and else counts as on screen. A
 * write is sealed before [cache] opens its transaction, so other writes do not wait for the cipher.
 */
class SealedMailCache(
    private val cache: MailCache,
    private val cipher: TextCipher,
    private val opening: CoroutineContext? = null,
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
            withContext(place()) { cipher.open(sealed, valueContext(loginId, key)) }
        }

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ) {
        val sealed = withContext(place()) { SealedWrite(loginId).apply(changes).steps }
        cache.write(loginId) { sealed.forEach { it() } }
    }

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

    private suspend fun place(): CoroutineContext = opening ?: CpuScheduler.shared.inherited(WorkPriority.High)

    private suspend fun opened(
        loginId: String,
        kind: CacheKind,
        sealed: Map<String, String>,
    ): Map<String, String> =
        if (sealed.isEmpty()) {
            emptyMap()
        } else {
            sealed.entries
                .mapInParallel(place()) { (id, json) ->
                    cipher.open(json, objectContext(loginId, kind, id))?.let { id to it }
                }.toMap()
        }

    private inner class SealedWrite(
        private val loginId: String,
    ) : CacheWrite {
        val steps = mutableListOf<CacheWrite.() -> Unit>()

        override fun put(
            kind: CacheKind,
            id: String,
            json: String,
            receivedMillis: Long?,
        ) {
            val sealed = cipher.seal(json, objectContext(loginId, kind, id))
            steps += { put(kind, id, sealed, receivedMillis) }
        }

        override fun remove(
            kind: CacheKind,
            ids: Collection<String>,
        ) {
            steps += { remove(kind, ids) }
        }

        override fun clear(kind: CacheKind) {
            steps += { clear(kind) }
        }

        override fun putValue(
            key: String,
            value: String?,
        ) {
            val sealed = value?.let { cipher.seal(it, valueContext(loginId, key)) }
            steps += { putValue(key, sealed) }
        }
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
