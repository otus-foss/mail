package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.MailboxObject
import com.otusfoss.mail.core.mail.ThreadObject
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.mailbox.MailboxList
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.mailbox.saveMailboxes
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JmapConversationMessagesTest {
    private val login = ADA_LOGIN
    private val store = InMemoryLoginStore().apply { save(login, "secret") }
    private val server = FakeMailServer(MAILBOXES, THREAD)
    private val cache = InMemoryMailCache()
    private val pages =
        JmapConversationMessages(
            JmapConnections(JmapClient(stalwartLike(api = server::answer)), store),
            cache,
            Mailboxes(cache),
            zone = { TimeZone.UTC },
        )

    private val sender = MailSender("Grace", "grace@example.org", "ada")
    private val row =
        MailMessage(
            "ada/r2",
            sender,
            "Plans",
            "",
            ReceivedAt("2026-10-03", "09:00"),
            MailLocation(
                "Inbox",
                "Ada",
                "ada",
                "ada@example.org",
                mailboxId = "a",
                mailboxIds = setOf("a", "s"),
                mailboxRole = MailboxRole.Inbox,
            ),
            emailId = "r2",
            conversation =
                MailConversation(
                    threadId = "t1",
                    messageCount = 3,
                    last = ThreadEmail(sender, emptyList(), ReceivedAt("2026-10-04", "09:00")),
                    senders = listOf(sender),
                    answered = false,
                    members = emptyList(),
                ),
        )

    @Test
    fun everyMessageOfTheThreadIsAPageNewestFirstWithoutDrafts() =
        runTest {
            cache.write("ada") {
                saveMailboxes(
                    MailboxList(
                        listOf(MailboxObject("s", "Sent", role = "sent"), MailboxObject("x", "Trash", role = "trash")),
                        state = null,
                    ),
                )
            }
            val messages = pages.load(row)?.pages.orEmpty()
            assertEquals(
                listOf("ada/s1", "ada/r2", "ada/r1"),
                messages.map { it.id },
                "Drafts and deleted mail stay out",
            )
            assertTrue(messages.all { it.conversation == null }, "An action on a page changes only its email")
            assertEquals("Re: Plans", messages.first().subject)
            assertEquals("s" to "Sent", messages.first().location.mailboxId to messages.first().location.mailbox)
            assertEquals("a" to "Inbox", messages[1].location.mailboxId to messages[1].location.mailbox)
            assertEquals(setOf("s"), messages.first().location.mailboxIds)
            assertEquals("ada@example.org", messages.first().location.accountAddress)
            assertTrue("\"Thread/get\"" in server.bodies.single(), "The thread loads in one request")
        }

    @Test
    fun aPageFromTheRowsSenderKeepsItsOwnServerCheck() =
        runTest {
            val verifiedRow = row.copy(sender = sender.copy(brandDomain = "example.org"))
            val fromGrace =
                pages
                    .load(verifiedRow)
                    ?.pages
                    .orEmpty()
                    .filter { it.sender.address == sender.address }
            assertTrue(fromGrace.isNotEmpty())
            assertTrue(fromGrace.all { it.sender.brandDomain == null }, "These emails carry no DMARC pass")
        }

    @Test
    fun offlineTheListsSavedThreadAnswersAndAnUnknownOneGivesNull() =
        runTest {
            assertEquals(true, pages.load(row)?.complete)
            server.down = true
            assertNull(pages.load(row)?.pages, "Nothing was saved for this thread")
            cache.write("ada") {
                putObject(CacheKind.Thread, "t1", ThreadObject.serializer(), ThreadObject("t1", listOf("r1", "r2")))
                listOf("r1" to "2026-10-01T09:00:00Z", "r2" to "2026-10-03T09:00:00Z").forEach { (id, at) ->
                    val email = EmailObject(id, threadId = "t1", mailboxIds = mapOf("a" to true), receivedAt = at)
                    putObject(CacheKind.Email, id, EmailObject.serializer(), email)
                }
            }
            assertEquals(listOf("ada/r2", "ada/r1"), pages.load(row)?.pages?.map { it.id })
            assertEquals(false, pages.load(row)?.complete, "The device may lack some of the thread")
        }

    @Test
    fun offlineAMailTheListOnlyCountsMakesNoPage() =
        runTest {
            server.down = true
            cache.write("ada") {
                putObject(CacheKind.Thread, "t1", ThreadObject.serializer(), ThreadObject("t1", listOf("r1", "r2")))
                listOf(CacheKind.Email to "r2", CacheKind.Member to "r1").forEach { (kind, id) ->
                    val email = EmailObject(id, threadId = "t1", receivedAt = "2026-10-03T09:00:00Z")
                    putObject(kind, id, EmailObject.serializer(), email)
                }
            }

            assertEquals(listOf("ada/r2"), pages.load(row)?.pages?.map { it.id })
        }

    @Test
    fun aThreadTooLargeForOneGetArrivesInSmallerOnes() =
        runTest {
            server.maxIdsInGet = 2
            val session = STALWART_SESSION.replace("\"$CORE\": {}", "\"$CORE\": {\"maxObjectsInGet\": 2}")
            val chunked =
                JmapConversationMessages(
                    JmapConnections(JmapClient(stalwartLike(session = session, api = server::answer)), store),
                    cache,
                    Mailboxes(cache),
                    zone = { TimeZone.UTC },
                )
            assertEquals(listOf("ada/s1", "ada/r2", "ada/x1", "ada/r1"), chunked.load(row)?.pages?.map { it.id })
            assertEquals(1, server.fetchedIds().count { it.size > 2 }, "Only the back-reference asks for too many")
        }

    private companion object {
        const val MAILBOXES = """{"id": "a", "name": "Inbox", "role": "inbox"},
            {"id": "s", "name": "Sent", "role": "sent"}, {"id": "d", "name": "Drafts", "role": "drafts"},
            {"id": "x", "name": "Trash", "role": "trash"}"""

        const val CORE = "urn:ietf:params:jmap:core"

        val THREAD = """
            {"id": "r1", "threadId": "t1", "mailboxIds": {"a": true}, "keywords": {},
             "from": [{"name": "Grace", "email": "grace@example.org"}], "receivedAt": "2026-10-01T09:00:00Z"},
            {"id": "r2", "threadId": "t1", "mailboxIds": {"a": true}, "keywords": {},
             "from": [{"name": "Grace", "email": "grace@example.org"}], "subject": "Plans",
             "receivedAt": "2026-10-03T09:00:00Z"},
            {"id": "s1", "threadId": "t1", "mailboxIds": {"s": true}, "keywords": {},
             "from": [{"name": "Ada", "email": "ada@example.org"}], "subject": "Re: Plans",
             "receivedAt": "2026-10-04T09:00:00Z"},
            {"id": "d1", "threadId": "t1", "mailboxIds": {"d": true}, "keywords": {"${'$'}draft": true},
             "from": [{"name": "Ada", "email": "ada@example.org"}], "receivedAt": "2026-10-05T09:00:00Z"},
            {"id": "x1", "threadId": "t1", "mailboxIds": {"x": true}, "keywords": {},
             "from": [{"name": "Grace", "email": "grace@example.org"}], "receivedAt": "2026-10-02T09:00:00Z"}"""
    }
}
