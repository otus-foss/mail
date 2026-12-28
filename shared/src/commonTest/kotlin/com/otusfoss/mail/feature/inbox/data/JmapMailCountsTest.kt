package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mail.LIST_ID_PROPERTY
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.connections
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.mailSource
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class JmapMailCountsTest {
    private val server =
        FakeMailServer(
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "sc", "name": "Scheduled", "role": "scheduled"}""",
            listOf("a", "a", "sc", "sc")
                .mapIndexed { index, box ->
                    """{"id": "m$index", "threadId": "t-$box", "mailboxIds": {"$box": true}, "receivedAt": "2026-11-10T0$index:00:00Z"}"""
                }.joinToString(),
        )

    private suspend fun count(
        scope: MailScope,
        query: MailQuery = MailQuery(),
    ): Long? {
        val clock =
            object : Clock {
                override fun now() = Instant.parse("2026-11-10T12:00:00Z")
            }
        val connections = server.connections(adaLogins())
        val counts = JmapMailCounts(connections, Mailboxes(InMemoryMailCache()), { TimeZone.UTC }, clock)
        return counts.count(listOf(ADA_LOGIN), scope, query)
    }

    @Test
    fun scheduledCountsEmailsWhileOtherFoldersCountConversations() =
        runTest {
            assertEquals(2, count(MailScope.Role(MailboxRole.Scheduled)))
            assertEquals(1, count(MailScope.Inbox))
        }

    @Test
    fun eachAccountWhoseServerIgnoresHeadersCountsItsNewslettersItself() =
        runTest {
            val work = JmapLogin("work", "https://work.example.org/.well-known/jmap", "ada@example.org", "Work")
            val logins = adaLogins(work)
            val cache = InMemoryMailCache()
            val own = FakeMailServer("""{"id": "a", "name": "Inbox", "role": "inbox"}""", emailAt("m1", 9))
            val other = FakeMailServer("""{"id": "b", "name": "Inbox", "role": "inbox"}""", emailAt("m1", 9, "b"))
            own.ignoresHeaders = true
            listOf("ada" to own, "work" to other).forEach { (login, mail) ->
                mail.update("m1") { it.at(LIST_ID_PROPERTY, JsonPrimitive("<news.example.org>")) }
                mail.source(logins, cache).messages(MailScope.Inbox, MailQuery(logins = setOf(login)))
            }
            val both =
                mailSource(
                    adaConnections(store = logins) { body ->
                        if ("\"inMailbox\":\"b\"" in body) other.answer(body) else own.answer(body)
                    },
                    cache,
                )
            val newsletters = MailQuery(InboxFilters(types = setOf(TypeFacet.Newsletters)))

            assertEquals(2, both.count(MailScope.Inbox, newsletters))
        }

    @Test
    fun readConversationsGoUncounted() =
        runTest {
            val read = MailQuery(InboxFilters(status = ReadStatus.Read))
            assertNull(count(MailScope.Inbox, read), "The server would count a thread with any read email")
        }
}
