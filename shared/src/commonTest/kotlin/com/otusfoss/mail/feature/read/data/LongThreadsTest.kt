package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.mailSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Opening a long conversation again: what it asks the server for, and that the pages stay right. */
class LongThreadsTest {
    private val server = FakeMailServer(MAILBOXES)
    private val cache = InMemoryMailCache()
    private val connections = adaConnections(api = server::answer)
    private val source = mailSource(connections, cache, zone = { TimeZone.UTC })
    private val pages = conversations(cache)

    private fun conversations(
        cache: InMemoryMailCache,
        session: String = STALWART_SESSION,
    ) = JmapConversationMessages(
        adaConnections(session, api = server::answer),
        cache,
        Mailboxes(cache),
        zone = { TimeZone.UTC },
        saving = CoroutineScope(Dispatchers.Unconfined),
    )

    private suspend fun row(): MailMessage = source.messages(MailScope.Inbox, MailQuery()).messages.single()

    private suspend fun open(row: MailMessage): List<MailMessage> = pages.load(row)?.pages.orEmpty()

    /** What a device that kept none of [row]'s conversation shows. */
    private suspend fun fresh(row: MailMessage): List<MailMessage> {
        cache.write("ada") { clear(CacheKind.Page) }
        return open(row)
    }

    private suspend fun keptIds() = cache.readAll("ada", CacheKind.Page).keys

    private fun arrive(
        number: Int,
        mailbox: String = "a",
        keywords: String = "",
    ) = server.add(mail(number, mailbox, keywords))

    @Test
    fun openingAgainAsksOnlyForMarks() =
        runTest {
            repeat(LONG_THREAD) { arrive(it) }
            val row = row()
            val first = open(row)
            server.calls.clear()
            server.bodies.clear()

            assertEquals(first, open(row))
            assertEquals(1, server.bodies.size)
            assertEquals(listOf(THREAD_ID, MARKS), server.calls("Email/get").map { it.properties })
        }

    @Test
    fun theOpenedAndTheNewestMailKnowTheirReferencesInOneRequest() =
        runTest {
            repeat(LONG_THREAD) { arrive(it) }
            val newest = row()
            repeat(2) {
                server.bodies.clear()
                assertEquals(setOf(newest.emailId), knownReferences(open(newest)))
                assertEquals(1, server.bodies.size)
            }
            // A search can open an older mail, whose copy came without them.
            repeat(2) {
                server.bodies.clear()
                assertEquals(setOf(newest.emailId, "m3"), knownReferences(open(newest.copy(emailId = "m3"))))
                assertEquals(1, server.bodies.size)
            }
        }

    @Test
    fun aNewMailKnowsItsReferencesWhetherTheListKnowsItOrNot() =
        runTest {
            repeat(LONG_THREAD) { arrive(it) }
            val before = row()
            open(before)
            arrive(LONG_THREAD)
            assertTrue("m$LONG_THREAD" in knownReferences(open(before)))
            arrive(LONG_THREAD + 1)
            assertTrue("m${LONG_THREAD + 1}" in knownReferences(open(row())))
        }

    private fun knownReferences(pages: List<MailMessage>): Set<String> {
        val known = pages.filter { it.references != null }
        assertTrue(known.all { it.references == listOf("m0@example.org") })
        return known.map { it.emailId }.toSet()
    }

    @Test
    fun aShortConversationIsReadWholeAndNotKept() =
        runTest {
            repeat(LONG_THREAD - 1) { arrive(it) }
            val row = row()
            open(row)
            server.bodies.clear()

            assertEquals(LONG_THREAD - 1, open(row).size)
            assertEquals(1, server.bodies.size)
            assertEquals(emptySet(), keptIds())
        }

    @Test
    fun aNewMailTheListKnowsComesInTheSameRequest() =
        runTest {
            repeat(LONG_THREAD) { arrive(it) }
            open(row())
            arrive(LONG_THREAD)
            val row = row()
            server.calls.clear()
            server.bodies.clear()

            assertEquals("ada/m$LONG_THREAD", open(row).first().id)
            assertEquals(1, server.bodies.size)
            assertEquals(listOf("m$LONG_THREAD"), server.fetchedIds().last())
        }

    @Test
    fun aNewMailTheListDoesNotKnowComesInASecondRequest() =
        runTest {
            repeat(LONG_THREAD) { arrive(it) }
            val row = row()
            open(row)
            arrive(LONG_THREAD)
            server.bodies.clear()

            assertEquals(LONG_THREAD + 1, open(row).size)
            assertEquals(2, server.bodies.size)
            assertTrue("m$LONG_THREAD" in keptIds())
        }

    @Test
    fun aNewDraftTakesNoSecondRequest() =
        runTest {
            repeat(LONG_THREAD) { arrive(it) }
            val row = row()
            open(row)
            arrive(LONG_THREAD, mailbox = "d", keywords = "\"\$draft\": true")
            server.bodies.clear()

            assertEquals(LONG_THREAD, open(row).size)
            assertEquals(1, server.bodies.size)
        }

    @Test
    fun marksMovesAndDeletionsShow() =
        runTest {
            repeat(LONG_THREAD + 4) { arrive(it) }
            val row = row()
            open(row)
            server.update("m1") { it + ("keywords" to flags("\$seen", "\$flagged")) }
            server.update("m2") { it + ("mailboxIds" to flags("s")) }
            server.update("m3") { it + ("mailboxIds" to flags("x")) }
            server.destroy("m4")

            val shown = open(row)

            assertEquals(fresh(row), shown)
            val page = shown.first { it.emailId == "m1" }
            assertTrue(page.attributes.flagged && !page.attributes.unread)
            assertEquals("Sent", shown.first { it.emailId == "m2" }.location.mailbox)
            assertTrue(shown.none { it.emailId in setOf("m3", "m4") })
            assertFalse("m4" in keptIds(), "A deleted mail leaves the device")
        }

    @Test
    fun anIdThatStandsForAnotherMailReadsTheWholeConversation() =
        runTest {
            repeat(LONG_THREAD) { arrive(it) }
            val row = row()
            open(row)
            // Same second, so only the size tells them apart.
            server.update("m3") { it + ("subject" to JsonPrimitive("Another mail")) + ("size" to JsonPrimitive(9)) }

            assertEquals("Another mail", open(row).first { it.emailId == "m3" }.subject)
            assertEquals(fresh(row), open(row))
        }

    @Test
    fun pagesReadWithOtherPropertiesAreReadAgain() =
        runTest {
            repeat(LONG_THREAD) { arrive(it) }
            val row = row()
            val shown = open(row)
            cache.write("ada") {
                put(CacheKind.Page, "m1", """{"id": "m1", "receivedAt": "2026-10-01T01:00:00Z", "otus:readWith": 1}""")
            }

            assertEquals(shown, open(row))
        }

    @Test
    fun offlineAfterARestartTheKeptMailsShowAsTheListLastSawThem() =
        runTest {
            repeat(LONG_THREAD + 4) { arrive(it) }
            open(row())
            server.update("m1") { it + ("keywords" to flags("\$seen", "\$flagged")) }
            server.update("m2") { it + ("mailboxIds" to flags("s")) }
            server.update("m3") { it + ("mailboxIds" to flags("x")) }
            server.destroy("m4")
            val row = row()

            server.down = true
            val shown = conversations(cache).load(row)
            server.down = false

            assertEquals(false, shown?.complete)
            assertEquals(fresh(row), shown?.pages)
        }

    @Test
    fun offlineAKeptMailWhoseIdNowStandsForAnotherStaysOut() =
        runTest {
            repeat(LONG_THREAD) { arrive(it) }
            open(row())
            server.update("m3") { it + ("receivedAt" to JsonPrimitive("2026-09-30T03:00:00Z")) }
            cache.write("ada") { clear(CacheKind.Member) }
            val row = row()
            server.down = true

            val shown = open(row).map { it.emailId }

            assertTrue("m3" !in shown)
            assertEquals(LONG_THREAD, shown.size + 1)
        }

    @Test
    fun aThreadLargerThanOneGetOpensAgainInSmallerOnes() =
        runTest {
            repeat(LONG_THREAD) { arrive(it) }
            val row = row()
            server.maxIdsInGet = GET_LIMIT
            val core = "\"urn:ietf:params:jmap:core\""
            val limited =
                conversations(
                    cache,
                    STALWART_SESSION.replace("$core: {}", "$core: {\"maxObjectsInGet\": $GET_LIMIT}"),
                )
            val first = limited.load(row)?.pages

            assertEquals(LONG_THREAD, first?.size)
            assertEquals(first, limited.load(row)?.pages)
        }

    private companion object {
        const val GET_LIMIT = 5

        val THREAD_ID = setOf("id", "threadId")
        val MARKS = setOf("id", "keywords", "mailboxIds", "receivedAt", "size")

        const val MAILBOXES = """{"id": "a", "name": "Inbox", "role": "inbox"},
            {"id": "s", "name": "Sent", "role": "sent"}, {"id": "d", "name": "Drafts", "role": "drafts"},
            {"id": "x", "name": "Trash", "role": "trash"}"""

        fun mail(
            number: Int,
            mailbox: String,
            keywords: String,
        ) = """{"id": "m$number", "threadId": "t1", "mailboxIds": {"$mailbox": true}, "keywords": {$keywords},
            "from": [{"name": "Ruby Stein", "email": "ruby@example.org"}], "subject": "Plans $number",
            "messageId": ["m$number@example.org"], "references": ["m0@example.org"],
            "size": ${1_000 + number}, "receivedAt": "2026-10-01T${number.toString().padStart(2, '0')}:00:00Z"}"""

        fun flags(vararg names: String) = JsonObject(names.associateWith { JsonPrimitive(true) })

        operator fun JsonObject.plus(entry: Pair<String, JsonElement>) = JsonObject(toMap() + entry)

        val JsonObject.properties: Set<String>
            get() = (get("properties") as JsonArray).map { it.jsonPrimitive.content }.toSet()
    }
}
