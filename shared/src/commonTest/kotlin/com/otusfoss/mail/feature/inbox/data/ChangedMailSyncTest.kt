package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.messages.data.EmailChangeQueue
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.INBOX_AND_RECEIPTS
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.emailWriter
import com.otusfoss.mail.testing.ids
import com.otusfoss.mail.testing.mailSource
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A sync asks for the marks of mail the device holds, and reads only mail it lacks in full. */
class ChangedMailSyncTest {
    private val cache = InMemoryMailCache()
    private val server = FakeMailServer(INBOX_AND_RECEIPTS, listOf(M1, M2, REPLY, FILED).joinToString())

    /** Runs before the server answers an `Email/get` of marks, and may fail it. */
    private var beforeMarks: () -> Unit = {}

    /** Whether `Thread/changes` names no thread, as James answers. */
    private var silentThreads = false
    private val connections = connections(STALWART_SESSION)
    private val queue = EmailChangeQueue(connections, cache, store = null)
    private val source = mailSource(connections, cache, queue = queue)

    private fun connections(session: String) =
        adaConnections(session, adaLogins()) { body ->
            if (MARKS in body) beforeMarks()
            server.answer(body).let { if (silentThreads) it.replace(THREAD_UPDATES, "$1[]") else it }
        }

    private suspend fun load(scope: MailScope = MailScope.Inbox): InboxSnapshot = source.messages(scope, MailQuery())

    private suspend fun cached(scope: MailScope = MailScope.Inbox) = source.cached(scope, MailQuery()).messages

    private fun flag(id: String) =
        server.update(id) { JsonObject(it + ("keywords" to JsonObject(mapOf("\$flagged" to JsonPrimitive(true))))) }

    /** What [action] asked the server to read, as `row`, `member`, `marks`, or `thread` and the ids. */
    private suspend fun reads(action: suspend () -> Unit): List<Pair<String, Set<String>>> {
        val before = server.calls.size
        action()
        return server.calls.drop(before).mapNotNull { (name, arguments) ->
            val ids = arguments.ids()?.toSet().orEmpty()
            val properties = arguments["properties"].toString()
            when {
                ids.isEmpty() || name !in setOf("Email/get", "Thread/get") -> null
                name == "Thread/get" -> "thread" to ids
                "preview" in properties -> "row" to ids
                "from" in properties -> "member" to ids
                else -> "marks" to ids
            }
        }
    }

    private fun List<MailMessage>.flagged() = filter { it.attributes.flagged }.map { it.emailId }

    @Test
    fun markedMailIsAskedForItsMarksAloneAndItsConversationForItsIds() =
        runTest {
            val subject = load().messages.single { it.emailId == "m1" }.subject
            flag("m1")
            flag("m2")
            val asked = listOf("thread" to setOf("t-m1", "t-m2"), "marks" to setOf("m1", "m2"))
            assertEquals(asked, reads { load() })
            assertEquals(listOf("m1", "m2"), cached().flagged())
            assertEquals(subject, cached().first().subject)
            assertEquals(
                listOf("m1", "reply"),
                cached()
                    .first()
                    .conversation!!
                    .members
                    .map { it.emailId }
                    .sorted(),
            )
        }

    @Test
    fun aMarkedThreadEmailThatIsNoRowIsAskedForItsMarks() =
        runTest {
            load()
            flag("reply")
            assertEquals(listOf("marks" to setOf("reply")), reads { load() })
            assertTrue(
                cached().first().conversation!!.members.single { it.emailId == "reply" }.flags.contains(
                    MessageFlag.Flagged,
                ),
            )
        }

    @Test
    fun aMarkedMailBringsAReplyThatThreadChangesLeftOut() =
        runTest {
            load()
            silentThreads = true
            server.add(emailAt("sent", 12, "r").replace("t-sent", "t-m1"))
            flag("m1")
            assertTrue("member" to setOf("sent") in reads { load() })
            assertEquals(3, cached().first().conversation!!.messageCount)
        }

    @Test
    fun aMailTheServerMovedToAnotherThreadShowsThatConversation() =
        runTest {
            load()
            server.update("m1") { JsonObject(it + ("threadId" to JsonPrimitive("t-m2"))) }
            server.add(emailAt("late", 6, "r").replace("t-late", "t-m2"))
            load()
            assertEquals(listOf("m1", "reply"), cached().map { it.emailId })
            assertEquals(3, cached().first().conversation!!.messageCount)
        }

    @Test
    fun aMovedMailLeavesOneListAndShowsInTheOther() =
        runTest {
            load(RECEIPTS)
            load()
            server.update("m2") { JsonObject(it + ("mailboxIds" to JsonObject(mapOf("r" to JsonPrimitive(true))))) }
            load()
            assertEquals(listOf("m1"), cached().map { it.emailId })
            val reads = reads { load(RECEIPTS) }
            assertEquals(listOf("m2", "filed"), cached(RECEIPTS).map { it.emailId })
            assertTrue(reads.isEmpty(), "The first sync brought the mail up to date for both lists")
        }

    @Test
    fun mailOnlyAnotherListHoldsIsBroughtUpToDateToo() =
        runTest {
            load(RECEIPTS)
            load()
            flag("filed")
            load()
            assertEquals(listOf("filed"), cached(RECEIPTS).flagged())
        }

    @Test
    fun aRowAnOlderReleaseReadIsReadInFullOnceItChanges() =
        runTest {
            load()
            val old = Json.parseToJsonElement(cache.read(ADA_LOGIN.id, CacheKind.Email, setOf("m2")).getValue("m2"))
            val lacking = JsonObject(old.jsonObject - "subject" - "otus:readWith")
            cache.write(ADA_LOGIN.id) { put(CacheKind.Email, "m2", lacking.toString()) }
            flag("m2")
            val reads = reads { load() }
            assertTrue("row" to setOf("m2") in reads, "$reads")
            assertEquals("Hi", cached().last().subject)

            flag("m2")
            val marks = listOf("thread" to setOf("t-m2"), "marks" to setOf("m2"))
            assertEquals(marks, reads { load() }, "The second change needs its marks alone")
        }

    @Test
    fun mailDeletedBeforeItsMarksAreReadLeavesTheList() =
        runTest {
            load()
            flag("m2")
            beforeMarks = { if (server.email("m2") != null) server.destroy("m2") }
            load()
            assertEquals(listOf("m1"), cached().map { it.emailId })
            assertEquals(listOf("m1"), load().messages.map { it.emailId })
        }

    @Test
    fun aChangeDuringTheSyncArrivesWithTheNextOne() =
        runTest {
            load()
            flag("m1")
            var changed = false
            beforeMarks = {
                if (!changed) flag("m2")
                changed = true
            }
            assertEquals(listOf("m1"), load().messages.flagged())
            assertEquals(listOf("m1", "m2"), load().messages.flagged())
        }

    @Test
    fun aWaitingLocalMarkStaysOnTopOfTheServersMarks() =
        runTest {
            val message = load().messages.single { it.emailId == "m2" }
            server.refusedUpdates = setOf("m2")
            server.updateRefusal = "rateLimit"
            emailWriter(connections, cache, queue).mark(listOf(message), MessageFlag.Read, on = true)
            flag("m2")
            val shown = load().messages.single { it.emailId == "m2" }
            assertTrue(shown.attributes.flagged)
            assertFalse(shown.attributes.unread)
        }

    @Test
    fun marksArriveInPiecesTheServerAllows() =
        runTest {
            val small = STALWART_SESSION.replace("\"$CORE\": {}", "\"$CORE\": {\"maxObjectsInGet\": 2}")
            server.maxIdsInGet = 2
            val source = mailSource(connections(small), cache)
            source.messages(MailScope.Inbox, MailQuery())
            listOf("m1", "m2", "reply").forEach(::flag)
            val reads = reads { source.messages(MailScope.Inbox, MailQuery()) }
            assertEquals(listOf("thread", "marks", "marks"), reads.map { it.first })
            assertEquals(listOf("m1", "m2"), cached().flagged())

            server.forgotStates = true
            flag("m2")
            val again = reads { source.messages(MailScope.Inbox, MailQuery()) }
            assertTrue(again.none { it.first in setOf("row", "member") || it.second.size > 2 }, "$again")
        }

    @Test
    fun aForgottenStateReadsMarksAndOnlyTheMailTheDeviceLacks() =
        runTest {
            load()
            flag("m1")
            server.destroy("m2")
            server.add(emailAt("sent", 12, "r").replace("t-sent", "t-m1"))
            server.forgotStates = true
            val reads = reads { load() }
            assertEquals(
                listOf("thread" to setOf("t-m1"), "marks" to setOf("m1", "reply"), "member" to setOf("sent")),
                reads,
            )
            val row = cached().single()
            assertTrue(row.attributes.flagged)
            assertEquals(3, row.conversation!!.messageCount)
        }

    @Test
    fun anIdThatStandsForAnotherMailAfterAForgottenStateIsReadInFull() =
        runTest {
            load()
            server.forgotStates = true
            server.update("m2") { old ->
                val other = Json.parseToJsonElement(emailAt("m2", 11)).jsonObject
                JsonObject(old + other + ("subject" to JsonPrimitive("Another mail")))
            }
            assertEquals(listOf("Another mail", "Hi"), load().messages.map { it.subject })
        }

    @Test
    fun aConnectionLostWhileReadingMarksLeavesTheChangesForTheNextSync() =
        runTest {
            load()
            flag("m2")
            beforeMarks = { throw IOException("The connection is lost") }
            val failed = load()
            assertEquals(1, failed.unavailable.size)
            assertEquals(emptyList(), failed.messages.flagged())
            assertEquals(2, failed.messages.size, "The cached rows stay")
            beforeMarks = {}
            assertEquals(listOf("m2"), load().messages.flagged())
        }

    private companion object {
        const val CORE = "urn:ietf:params:jmap:core"
        const val MARKS = """"properties":["id","keywords","mailboxIds""""
        val THREAD_UPDATES = Regex("""(\["Thread/changes",\{[^}]*"updated":)\[[^]]*]""")
        val RECEIPTS = MailScope.Folder(ADA_LOGIN.id, "r")
        val M1 = emailAt("m1", 10)
        val M2 = emailAt("m2", 9)
        val REPLY = emailAt("reply", 8).replace("t-reply", "t-m1")
        val FILED = emailAt("filed", 7, "r")
    }
}
