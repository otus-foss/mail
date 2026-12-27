package com.otusfoss.mail.core.reminders.data

import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.reminders.domain.ReminderReason
import com.otusfoss.mail.core.reminders.domain.ReplyFinding
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.testing.RUBY
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class JmapReplyLookupTest {
    private val calls = mutableListOf<String>()
    private val sent = Instant.parse("2026-10-30T12:00:00Z")
    private val mail = email("e9", "ada@example.org", "2026-10-30T12:00:01Z")
    private val reason =
        ReminderReason.NoReply(
            "m1@otus.mail",
            listOf(RUBY),
            sent.toEpochMilliseconds(),
            ReplyWait.Days(3),
        )
    private var own: OwnAddresses? =
        OwnAddresses(mapOf("ada" to listOf("ada@example.org"), "work" to listOf("ada@work.example")))

    /** What a server with these [thread] emails, and these [named] by a header search, says of the mail. */
    private suspend fun find(
        vararg thread: String,
        named: String = found(),
        batch: String = found(),
    ): ReplyFinding {
        val connections =
            adaConnections { body ->
                calls += body
                when {
                    "Thread/get" in body -> threadAnswer(thread.toList())
                    "Email/query" in body -> named
                    else -> batch
                }
            }
        return JmapReplyLookup(connections) { own }.find(MessageKey("ada", "e9"), reason)
    }

    @Test
    fun aLaterMessageInTheThreadIsAReply() =
        runTest {
            assertEquals(ReplyFinding.Replied, find(mail, email("e10", "ruby@example.org")))
            assertEquals(1, calls.size, "The thread told, so nothing is searched")
        }

    @Test
    fun aReplyInAnotherThreadIsFoundByItsHeaders() =
        runTest {
            val reply = email("e11", "ruby@example.org", more = """, "inReplyTo": ["m1@otus.mail"]""")
            assertEquals(ReplyFinding.Replied, find(mail, named = found(reply)))
            assertTrue("""["In-Reply-To","m1@otus.mail"]""" in calls.last())
            assertTrue("""["References","m1@otus.mail"]""" in calls.last())
        }

    @Test
    fun aLooseHeaderMatchIsNoReply() =
        runTest {
            val other = email("e11", "ruby@example.org", more = """, "references": ["m10@otus.mail"]""")
            assertEquals(ReplyFinding.NoReply, find(mail, named = found(other)))
        }

    @Test
    fun automaticRepliesReportsAndOwnMailAreNoReply() =
        runTest {
            val thread =
                arrayOf(
                    mail,
                    email(
                        "e10",
                        "ruby@example.org",
                        more = """, "header:Auto-Submitted:asText": "auto-replied; x=y"""",
                    ),
                    email(
                        "e11",
                        "post@example.org",
                        more = """, "header:Content-Type:asRaw": " Multipart/Report; a=b"""",
                    ),
                    email("e12", "post@example.org", more = """, "header:Return-Path:asRaw": " <>""""),
                    email("e13", "Ada@Example.org"),
                    email("e14", "ada@work.example"),
                )
            assertEquals(ReplyFinding.NoReply, find(*thread))
        }

    @Test
    fun autoSubmittedNoIsAPersonsReply() =
        runTest {
            val reply = email("e10", "ruby@example.org", more = """, "header:Auto-Submitted:asText": "no"""")
            assertEquals(ReplyFinding.Replied, find(mail, reply))
        }

    @Test
    fun aMailThatIsADraftAgainOrDeletedWaitsForNothing() =
        runTest {
            val draft = email("e9", "ada@example.org", keywords = """{"${'$'}draft": true}""")
            assertEquals(ReplyFinding.Gone, find(draft))
            assertEquals(ReplyFinding.Gone, find())
        }

    @Test
    fun aServerThatCannotSearchHeadersLeavesItToTheThread() =
        runTest { assertEquals(ReplyFinding.NoReply, find(mail, named = failed("unsupportedFilter"))) }

    @Test
    fun aFailedLookupIsUnknown() =
        runTest { assertEquals(ReplyFinding.Unknown, find(mail, named = failed("serverUnavailable"))) }

    @Test
    fun moreMatchesThanOneGetTakesAreReadInBatches() =
        runTest {
            val reply = email("e11", "ruby@example.org", more = """, "inReplyTo": ["m1@otus.mail"]""")
            val batch = """{"methodResponses": [["Email/get", {"state": "e", "list": [$reply]}, "c0"]]}"""
            assertEquals(ReplyFinding.Replied, find(mail, named = tooLarge, batch = batch))
            assertTrue(""""ids":["e11"]""" in calls.last())
        }

    @Test
    fun matchesTheServerWillNotGiveAreUnknown() =
        runTest {
            val refused = """{"methodResponses": [["error", {"type": "requestTooLarge"}, "c0"]]}"""
            assertEquals(ReplyFinding.Unknown, find(mail, named = tooLarge, batch = refused))
            assertEquals(ReplyFinding.Unknown, find(mail, named = failed("invalidArguments")))
        }

    private val tooLarge =
        """{"methodResponses": [
            ["Email/query", {"queryState": "q", "ids": ["e11"], "position": 0, "canCalculateChanges": false}, "c0"],
            ["error", {"type": "requestTooLarge"}, "c1"]]}"""

    @Test
    fun aPossibleReplyIsUnknownWhileTheUsersAddressesAre() =
        runTest {
            own = null
            assertEquals(ReplyFinding.Unknown, find(mail, email("e10", "ada@example.org")))
            assertEquals(ReplyFinding.NoReply, find(mail), "Without a message to judge, nobody replied")
        }

    private fun threadAnswer(emails: List<String>) =
        """{"methodResponses": [
            ["Email/get", {"state": "e", "list": [{"id": "e9", "threadId": "t1"}]}, "c0"],
            ["Thread/get", {"state": "t", "list": [{"id": "t1", "emailIds": ["e9"]}]}, "c1"],
            ["Email/get", {"state": "e", "list": [${emails.joinToString()}]}, "c2"]]}"""

    private fun found(vararg emails: String) =
        """{"methodResponses": [
            ["Email/query", {"queryState": "q", "ids": ["e11"], "position": 0, "canCalculateChanges": false}, "c0"],
            ["Email/get", {"state": "e", "list": [${emails.joinToString()}]}, "c1"]]}"""

    /** The query fails with [type], and the lookup that names its ids for that reason (RFC 8620, section 3.7). */
    private fun failed(type: String) =
        """{"methodResponses": [["error", {"type": "$type"}, "c0"],
            ["error", {"type": "invalidResultReference"}, "c1"]]}"""

    private fun email(
        id: String,
        from: String,
        receivedAt: String = "2026-11-01T09:00:00Z",
        keywords: String = "{}",
        more: String = "",
    ) = """{"id": "$id", "from": [{"email": "$from"}], "receivedAt": "$receivedAt", "keywords": $keywords$more}"""
}
