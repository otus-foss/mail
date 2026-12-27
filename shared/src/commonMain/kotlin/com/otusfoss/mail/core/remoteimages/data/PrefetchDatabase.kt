package com.otusfoss.mail.core.remoteimages.data

import app.cash.sqldelight.db.SqlDriver
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.SealedMailCache
import com.otusfoss.mail.core.cache.SqlMailCache
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

/**
 * Where [PrefetchJobs] keeps its rows. It [exists] only from the first saved job until [delete], so
 * a device that never uses the relay route neither creates nor opens it.
 */
interface PrefetchDatabase {
    val exists: Boolean

    /** The rows, created when none exist; opened once until [delete]. */
    fun open(): MailCache

    /** Removes every row, also those that no longer open, without reading any. */
    fun delete()
}

/** Keeps the rows for the life of the process, for previews, tests, and platforms without a database. */
class InMemoryPrefetchDatabase : PrefetchDatabase {
    private var rows: MailCache? = null

    override val exists: Boolean get() = rows != null

    override fun open(): MailCache = rows ?: InMemoryMailCache().also { rows = it }

    override fun delete() {
        rows = null
    }
}

/** The rows in the SQLite file at [path], which [connect] opens, each sealed by [cipher]. */
class SqlPrefetchDatabase(
    private val path: String,
    private val cipher: TextCipher,
    private val connect: () -> SqlDriver,
) : PrefetchDatabase {
    private var driver: SqlDriver? = null
    private var rows: MailCache? = null

    override val exists: Boolean get() = SystemFileSystem.exists(Path(path))

    override fun open(): MailCache =
        rows ?: SealedMailCache(SqlMailCache(connect().also { driver = it }), cipher).also { rows = it }

    /** The main file goes last: while it exists, a removal cut short is known and runs again. */
    override fun delete() {
        val open = driver
        driver = null
        rows = null
        open?.close()
        listOf("-wal", "-shm", "-journal", "").forEach { suffix ->
            SystemFileSystem.delete(Path(path + suffix), mustExist = false)
        }
    }
}
