package com.otusfoss.mail.core.cache

import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * Keeps the cache in an SQLite database through [driver], so it outlives the process. Platform
 * entry points create the driver for [MailDatabase.Schema]. Every call runs on [Dispatchers.IO].
 */
class SqlMailCache(
    driver: SqlDriver,
) : MailCache {
    private val database = MailDatabase(driver)
    private val objects = database.cachedObjectQueries
    private val values = database.cachedValueQueries

    override suspend fun read(
        loginId: String,
        kind: CacheKind,
        ids: Collection<String>,
    ): Map<String, String> =
        io {
            val chunks = ids.distinct().chunked(MAX_IDS_PER_QUERY)
            // Android opens every transaction as a write, which waits for a sync that is saving. One
            // query already reads one state of the database, so only several need a transaction.
            if (chunks.size > 1) {
                database.transactionWithResult { chunks.flatMap { rows(loginId, kind, it) } }.toMap()
            } else {
                chunks.flatMap { rows(loginId, kind, it) }.toMap()
            }
        }

    private fun rows(
        loginId: String,
        kind: CacheKind,
        ids: List<String>,
    ): List<Pair<String, String>> =
        objects.readByIds(loginId, kind.name, ids) { id, json -> id to json }.executeAsList()

    override suspend fun readAll(
        loginId: String,
        kind: CacheKind,
    ): Map<String, String> =
        io {
            objects
                .readKind(loginId, kind.name) { id, json -> id to json }
                .executeAsList()
                .toMap()
        }

    override suspend fun ids(
        loginId: String,
        kind: CacheKind,
    ): Set<String> =
        io {
            objects
                .readIds(loginId, kind.name)
                .executeAsList()
                .toSet()
        }

    override suspend fun value(
        loginId: String,
        key: String,
    ): String? = io { values.read(loginId, key).executeAsOneOrNull() }

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ) {
        io { database.transaction { SqlWrite(loginId).changes() } }
    }

    override suspend fun trim(
        kind: CacheKind,
        cutoffs: TrimCutoffs,
        spared: Map<String, SparedObject>,
    ) {
        io {
            database.transaction {
                val alone = cutoffs.byLogin.keys + spared.keys
                objects.trimOthers(kind.name, cutoffs.default, alone)
                alone.forEach { loginId ->
                    val before = cutoffs.of(loginId)
                    if (before != null) trimLogin(loginId, kind, before, spared[loginId])
                }
            }
        }
    }

    private fun trimLogin(
        loginId: String,
        kind: CacheKind,
        before: Long,
        spares: SparedObject?,
    ) {
        if (spares == null) {
            objects.trimLogin(loginId, kind.name, before)
        } else {
            objects
                .readOlder(loginId, kind.name, before) { id, json -> id to spares(id, json) }
                .executeAsList()
                .filterNot { (_, spared) -> spared }
                .map { (id, _) -> id }
                .chunked(MAX_IDS_PER_QUERY)
                .forEach { objects.deleteByIds(loginId, kind.name, it) }
        }
    }

    override suspend fun sizes(): Map<String, Long> =
        io {
            database.transactionWithResult {
                val rows =
                    objects.sizes { loginId, bytes -> loginId to bytes }.executeAsList() +
                        values.sizes { loginId, bytes -> loginId to bytes }.executeAsList()
                rows.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
            }
        }

    override suspend fun forget(loginId: String) {
        io {
            database.transaction {
                objects.forgetLogin(loginId)
                values.forgetLogin(loginId)
            }
        }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { cacheStorage(block) }

    /** Runs each change at once, inside the transaction [write] opened. */
    private inner class SqlWrite(
        private val loginId: String,
    ) : CacheWrite {
        override fun put(
            kind: CacheKind,
            id: String,
            json: String,
            receivedMillis: Long?,
        ) {
            objects.upsert(loginId, kind.name, id, json, receivedMillis)
        }

        override fun remove(
            kind: CacheKind,
            ids: Collection<String>,
        ) {
            ids.distinct().chunked(MAX_IDS_PER_QUERY).forEach { objects.deleteByIds(loginId, kind.name, it) }
        }

        override fun clear(kind: CacheKind) {
            objects.deleteKind(loginId, kind.name)
        }

        override fun putValue(
            key: String,
            value: String?,
        ) {
            if (value == null) values.delete(loginId, key) else values.upsert(loginId, key, value)
        }
    }

    private companion object {
        /**
         * Ids bound in one `IN` list. Older Android releases ship SQLite builds that allow only 999
         * bound variables per statement, and the login and kind take two more.
         */
        const val MAX_IDS_PER_QUERY = 500
    }
}
