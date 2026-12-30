package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.messages.data.JmapEmailWriter
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.messages.presentation.MarkOutcome
import com.otusfoss.mail.testing.ADA_INBOX
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.conversationOf
import com.otusfoss.mail.testing.emailWriter
import com.otusfoss.mail.testing.mailMessage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EmailMarksTest {
    /** A second login on another server, with the same credentials so the mock server accepts it. */
    private val work = JmapLogin("work", "https://work.example.org/.well-known/jmap", "ada@example.org", "Work")
    private val message = message("m1")
    private val updated = """{"methodResponses": [["Email/set", {"newState": "e2", "updated": {"m1": null}}, "c0"]]}"""

    /** A session that takes two objects per `/set` call. */
    private val smallBatches =
        STALWART_SESSION.replace(
            "\"urn:ietf:params:jmap:core\": {}",
            "\"urn:ietf:params:jmap:core\": {\"maxObjectsInSet\": 2}",
        )

    private fun message(
        id: String,
        loginId: String = "ada",
    ) = mailMessage("$loginId/$id", subject = "Order", location = ADA_INBOX.copy(accountId = loginId), emailId = id)

    private val sent = mutableListOf<String>()

    /** Accounts send at the same time, on the server's threads. */
    private val recording = Mutex()

    /** A writer for Ada and [work] whose server records each request in [sent] and answers it with [reply]. */
    private fun marker(
        session: String = STALWART_SESSION,
        reply: (String) -> String,
    ): JmapEmailWriter =
        emailWriter(
            adaConnections(session, adaLogins(work)) {
                recording.withLock { sent += it }
                reply(it)
            },
        )

    private suspend fun sentFor(
        flag: MessageFlag,
        on: Boolean,
    ): String {
        sent.clear()
        val marked = marker { updated }.mark(listOf(message), flag, on)
        assertEquals(setOf("ada/m1"), marked)
        return sent.single()
    }

    /** Updates every id a `/set` call names, except [refused] ones. */
    private fun setReply(
        body: String,
        refused: Set<String> = emptySet(),
    ): String {
        val (kept, changed) = updateIds(body).partition { it in refused }
        val updatedIds = changed.joinToString { "\"$it\": null" }
        val refusedIds = kept.joinToString { "\"$it\": {\"type\": \"forbidden\"}" }
        return """{"methodResponses": [["Email/set", {"newState": "e2", "updated": {$updatedIds},
            "notUpdated": {$refusedIds}}, "c0"]]}"""
    }

    private fun updateIds(body: String): List<String> = UPDATE.findAll(body).map { it.groupValues[1] }.toList()

    @Test
    fun eachMarkPatchesOnlyItsOwnKeyword() =
        runTest {
            val read = sentFor(MessageFlag.Read, on = true)
            assertTrue("\"update\":{\"m1\":{\"keywords/\$seen\":true}}" in read, read)
            val flag = sentFor(MessageFlag.Flagged, on = true)
            assertTrue("\"update\":{\"m1\":{\"keywords/\$flagged\":true}}" in flag, flag)
        }

    @Test
    fun turningAMarkOffRemovesTheKeyword() =
        runTest {
            val unread = sentFor(MessageFlag.Read, on = false)
            assertTrue("\"update\":{\"m1\":{\"keywords/\$seen\":null}}" in unread, unread)
        }

    @Test
    fun refusalsAndUnknownMessagesReportFailure() =
        runTest {
            val refused =
                marker {
                    """{"methodResponses": [["Email/set", {"newState": "e2",
                       "notUpdated": {"m1": {"type": "forbidden"}}}, "c0"]]}"""
                }
            assertEquals(emptySet(), refused.mark(listOf(message), MessageFlag.Flagged, true))
            val idle = marker { error("Nothing is sent") }
            val supplied = message.copy(emailId = "")
            assertEquals(
                emptySet(),
                idle.mark(listOf(supplied), MessageFlag.Read, true),
                "Supplied messages have no server id",
            )
            val gone = message.copy(location = message.location.copy(accountId = "gone"))
            assertEquals(emptySet(), idle.mark(listOf(gone), MessageFlag.Read, true), "A removed login sends nothing")
        }

    @Test
    fun manyMessagesTakeOneCallPerAccountWithinMaxObjectsInSet() =
        runTest {
            val messages = listOf(message("m1"), message("w1", "work"), message("m2"), message("m3"))
            val marked = marker(smallBatches) { setReply(it) }.mark(messages, MessageFlag.Read, true)
            assertEquals(messages.map { it.id }.toSet(), marked)
            // Accounts are asked at the same time, so only each account's own batches keep their order.
            val batches = sent.map(::updateIds)
            assertEquals(listOf(listOf("m1", "m2"), listOf("m3")), batches.filter { it.first().startsWith("m") })
            assertEquals(listOf(listOf("w1")), batches.filter { it.first().startsWith("w") })
            assertTrue(sent.all { CALL.findAll(it).count() == 1 }, "One Email/set call per request")
        }

    @Test
    fun refusedMessagesAreLeftOutAndFailedBatchesWait() =
        runTest {
            val messages = listOf(message("m1"), message("m2"), message("m3"), message("w1", "work"))
            val refused = marker(smallBatches) { setReply(it, refused = setOf("m2")) }
            assertEquals(setOf("ada/m1", "ada/m3", "work/w1"), refused.mark(messages, MessageFlag.Read, true))
            // The second batch of the first account fails.
            val failing = marker(smallBatches) { if ("\"m3\"" in it) "Service unavailable" else setReply(it) }
            assertEquals(
                messages.map { it.id }.toSet(),
                failing.mark(messages, MessageFlag.Read, true),
                "A batch the server did not get waits for it and counts as made",
            )
            val gone = message("g1", "gone")
            assertEquals(
                setOf("ada/m1"),
                marker { setReply(it) }.mark(listOf(gone, message("m1")), MessageFlag.Read, true),
            )
        }

    @Test
    fun aMarkAppliesToEveryEmailOfAConversationInTheMailbox() =
        runTest {
            val members = listOf("m1", "m2", "m3").map { ThreadMember(it, setOf("a"), "a") }
            val thread = message("m1").copy(conversation = conversationOf(members))
            val marked =
                marker(smallBatches) { setReply(it, refused = setOf("m2")) }
                    .mark(listOf(thread, message("m4")), MessageFlag.Read, true)
            assertEquals(setOf("ada/m4"), marked, "A conversation succeeds only when every member changed")
            assertEquals(listOf(listOf("m1", "m2"), listOf("m3", "m4")), sent.map(::updateIds))
        }

    @Test
    fun aRefusedRepresentativeAlsoLeavesTheConversationIncomplete() =
        runTest {
            val members = listOf("m1", "m2", "m3").map { ThreadMember(it, setOf("a"), "a") }
            val row = message("m1").copy(conversation = conversationOf(members))
            val changed =
                marker(smallBatches) { setReply(it, refused = setOf("m1")) }
                    .mark(listOf(row), MessageFlag.Read, true)
            assertTrue(changed.isEmpty())
        }

    @Test
    fun undoOfAMarkOnAConversationSetsBackOnlyTheEmailsItChanged() =
        runTest {
            val read = ThreadMember("m1", setOf("a"), "a", setOf(MessageFlag.Read))
            val unread = ThreadMember("m2", setOf("a"), "a")
            val row =
                message("m1").copy(
                    attributes = MailAttributes(unread = true),
                    conversation = conversationOf(listOf(read, unread)),
                )
            val writer = marker { setReply(it) }
            val marked = writer.mark(listOf(row), MessageFlag.Read, true)
            writer.mark(MarkOutcome(listOf(row), marked, MessageFlag.Read, on = true).changed, MessageFlag.Read, false)
            assertEquals(listOf(listOf("m1", "m2"), listOf("m2")), sent.map(::updateIds), "m1 was read before")
        }

    private companion object {
        val UPDATE = Regex("\"([^\"]+)\":\\{\"keywords/")
        val CALL = Regex("\\[\"Email/set\"")
    }
}
