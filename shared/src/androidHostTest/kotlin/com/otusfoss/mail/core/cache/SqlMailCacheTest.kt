package com.otusfoss.mail.core.cache

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Runs the cache contract on a real SQLite database, kept in memory. */
class SqlMailCacheTest : MailCacheContractTest() {
    override fun newCache(): MailCache = SqlMailCache(newDriver())

    private fun newDriver(): SqlDriver =
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { MailDatabase.Schema.create(it) }

    /** On Android a transaction waits for a save that is running, whatever it does. */
    @Test
    fun askingForManyIdsOpensNoTransaction() =
        runTest {
            var transactions = 0
            val driver = newDriver()
            val counting =
                object : SqlDriver by driver {
                    override fun newTransaction() = driver.newTransaction().also { transactions++ }
                }
            val cache = SqlMailCache(counting)
            val ids = (1..1_200).map { "e$it" }
            cache.write("ada") { ids.forEach { put(CacheKind.Email, it, it) } }
            assertEquals(1, transactions)

            assertEquals(ids.toSet(), cache.read("ada", CacheKind.Email, ids).keys)
            assertEquals(ids.toSet(), cache.held("ada", CacheKind.Email, ids))

            assertEquals(1, transactions)
        }
}
