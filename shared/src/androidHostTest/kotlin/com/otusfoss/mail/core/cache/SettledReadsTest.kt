package com.otusfoss.mail.core.cache

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.io.File
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** A read of the cache sees one moment of it, whenever saves land. */
class SettledReadsTest {
    private val ids = (1..1_200).map { "e$it" }
    private val file = File.createTempFile("settled", ".db")

    @AfterTest
    fun deleteDatabase() = listOf("", "-wal", "-shm").forEach { File(file.path + it).delete() }

    /** Runs [between] after each query outside a transaction, so it lands between two queries of a read. */
    private class Interrupted(
        private val driver: SqlDriver,
    ) : SqlDriver by driver {
        var between: () -> Unit = {}
        var queries = 0

        override fun <R> executeQuery(
            identifier: Int?,
            sql: String,
            mapper: (SqlCursor) -> QueryResult<R>,
            parameters: Int,
            binders: (SqlPreparedStatement.() -> Unit)?,
        ): QueryResult<R> =
            driver.executeQuery(identifier, sql, mapper, parameters, binders).also {
                queries++
                if (driver.currentTransaction() == null) between()
            }
    }

    private val driver =
        Interrupted(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { MailDatabase.Schema.create(it) })
    private val cache = SqlMailCache(driver)

    private suspend fun MailCache.save(version: Int) =
        write("ada") { ids.forEach { put(CacheKind.Email, it, "$version") } }

    private suspend fun MailCache.versions() =
        read("ada", CacheKind.Email, ids)
            .also {
                assertEquals(1_200, it.size)
            }.values
            .toSet()

    @Test
    fun aSaveInTheMiddleOfAReadShowsInAllOfItsRows() =
        runTest {
            cache.save(1)
            driver.queries = 0
            driver.between = {
                driver.between = {}
                runBlocking { cache.save(2) }
            }

            assertEquals(setOf("2"), cache.versions())
            assertEquals(6, driver.queries, "The read of three queries runs twice")
        }

    @Test
    fun aReadEndsWhileSavesKeepLanding() =
        runTest {
            var version = 1
            cache.save(version)
            driver.between = { runBlocking { cache.save(++version) } }

            assertEquals(1, cache.versions().size)
        }

    @Test
    fun aSaveThatFailedDoesNotRepeatAReadOrLaterOnes() =
        runTest {
            cache.save(1)
            driver.between = {
                driver.between = {}
                assertFailsWith<IllegalStateException> {
                    runBlocking {
                        cache.write("ada") {
                            put(CacheKind.Email, "e1", "2")
                            error("interrupted")
                        }
                    }
                }
            }
            driver.queries = 0

            repeat(2) { assertEquals(setOf("1"), cache.versions()) }
            assertEquals(6, driver.queries, "Two reads of three queries each run once")
        }

    @Test
    fun anAccountForgottenInTheMiddleOfAReadLeavesNothingToRead() =
        runTest {
            cache.save(1)
            driver.between = {
                driver.between = {}
                runBlocking { cache.forget("ada") }
            }

            assertEquals(emptyMap(), cache.read("ada", CacheKind.Email, ids))
        }

    @Test
    fun readsAndSavesAtTheSameTimeNeverMix() =
        runBlocking(Dispatchers.IO) {
            val settings =
                Properties().apply {
                    put("journal_mode", "WAL")
                    put("busy_timeout", "30000")
                }
            val shared =
                SqlMailCache(
                    JdbcSqliteDriver("jdbc:sqlite:${file.path}", settings).also { MailDatabase.Schema.create(it) },
                )
            shared.save(0)
            val saves = async { (1..150).forEach { shared.save(it) } }
            val readers =
                List(3) {
                    async {
                        val seen = mutableListOf<Set<String>>()
                        while (!saves.isCompleted) seen += shared.versions()
                        seen
                    }
                }
            val seen = readers.flatMap { it.await() }

            assertEquals(emptyList(), seen.filter { it.size != 1 })
            assertTrue(seen.toSet().size > 2, "Reads ran while saves landed")
            assertEquals(setOf("150"), shared.versions())
        }
}
