package com.otusfoss.mail.core.remoteimages.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.mail.core.cache.MailDatabase
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PrefetchJob
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class SqlPrefetchDatabaseTest {
    @get:Rule val folder = TemporaryFolder()
    private val file by lazy { File(folder.root, "jobs.db") }
    private var opens = 0
    private val now = System.currentTimeMillis()
    private val key = MessageKey("ada", "m1")
    private val jobs = mapOf(key to PrefetchJob(key.loginId, key.emailId, emptyList(), now, now))

    /** The jobs as a new process builds them over the same file. */
    private fun jobs() =
        PrefetchJobs(
            SqlPrefetchDatabase(file.path, MarkingTextCipher()) {
                opens++
                val fresh = !file.exists()
                JdbcSqliteDriver("jdbc:sqlite:$file").also { if (fresh) MailDatabase.Schema.create(it) }
            },
        )

    @Test
    fun theFileExistsOnlyWhileJobsAreKept() =
        runBlocking {
            val first = jobs()
            first.clear()
            first.read()
            assertEquals(0, opens)
            assertEquals(emptyList(), folder.root.list()!!.toList())

            first.write(jobs)
            assertEquals(jobs, first.read())
            assertEquals(jobs, jobs().read())
            assertEquals(2, opens)

            jobs().clear()
            assertEquals(2, opens)
            assertEquals(emptyList(), folder.root.list()!!.toList())
        }

    @Test
    fun aClearedQueueStartsAgainInTheSameProcess() =
        runBlocking {
            val store = jobs()
            store.write(jobs)
            store.read()
            store.clear()
            assertEquals(emptyMap(), store.read())

            store.read()
            store.write(jobs)

            assertEquals(jobs, jobs().read())
        }
}
