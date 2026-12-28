package com.otusfoss.mail.core.cache

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.mail.app.MailDeviceStores
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.INBOX_AND_RECEIPTS
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.connections
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.emailWriter
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A list longer than one query of the database, kept as the app keeps it, after the user's own actions. */
class OwnChangesTest {
    private val store = adaLogins()
    private val kept =
        SqlMailCache(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { MailDatabase.Schema.create(it) })
    private val cache = SealedMailCache(kept, MarkingTextCipher())
    private val server = FakeMailServer(INBOX_AND_RECEIPTS, (1..ROWS).joinToString(",") { emailAt("e$it", it % 24) })
    private val source = server.source(store, cache, limit = ROWS)

    private suspend fun shown() = source.cached(MailScope.Inbox, MailQuery()).messages

    @Test
    fun rowsMarkedReadShowSoInTheNextRead() =
        runTest {
            source.messages(MailScope.Inbox, MailQuery())
            assertEquals(ROWS, shown().count { it.attributes.unread })

            emailWriter(server.connections(store), cache).mark(shown(), MessageFlag.Read, on = true)

            assertEquals(ROWS, shown().size)
            assertEquals(0, shown().count { it.attributes.unread })
        }

    @Test
    fun aRowMovedAwayIsGoneFromTheNextRead() =
        runTest {
            source.messages(MailScope.Inbox, MailQuery())
            val moved = shown().last()

            assertTrue(emailWriter(server.connections(store), cache).move(moved, "r", leaving = setOf("a")))

            assertEquals(ROWS - 1, shown().size)
            assertTrue(moved.emailId !in shown().map { it.emailId })
        }

    @Test
    fun signingOutLeavesNothingToRead() =
        runTest {
            val services = MailServices(store, stores = MailDeviceStores(cache = cache))
            source.messages(MailScope.Inbox, MailQuery())
            val login = store.logins().single().id
            val ids = (1..ROWS).map { "e$it" }
            assertEquals(ROWS, cache.held(login, CacheKind.Email, ids).size)

            services.accounts.remove(login)

            CacheKind.entries.forEach { kind ->
                assertEquals(emptyMap(), cache.readAll(login, kind), kind.name)
                assertEquals(emptySet(), cache.held(login, kind, ids), kind.name)
                assertEquals(emptySet(), kept.ids(login, kind), kind.name)
            }
            assertEquals(null, kept.sizes()[login])
        }

    private companion object {
        const val ROWS = 1_100
    }
}
