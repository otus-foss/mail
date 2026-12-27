package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.messages.data.EmailChangeQueue
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.AnsweredMessage
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.feature.compose.domain.SendCheck
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.SUBMISSION_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.ids
import com.otusfoss.mail.testing.only
import com.otusfoss.mail.testing.receivedAt
import com.otusfoss.mail.testing.stalwartAnswering
import com.otusfoss.mail.testing.strings
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Finding a sent draft by its Message-ID after a send whose answer was lost. */
class JmapSendCheckerTest {
    private val draft = Draft(ADA_LOGIN.id, emailId = "d1", messageId = "x@otus.mail")
    private val answered = AnsweredMessage("o1", forwarded = false)
    private val sets = mutableListOf<JsonObject>()

    private val methods = mutableListOf<String>()

    /**
     * A server whose `Email/get` finds [found] and whose only submission, when [submitted] is set,
     * is `s1` with that `undoStatus`.
     */
    private fun checker(
        found: String,
        queryError: String? = null,
        submitted: String? = null,
    ): JmapSendChecker {
        val connections =
            adaConnections(SUBMISSION_SESSION) { body ->
                val responses =
                    Json.parseToJsonElement(body).jsonObject.getValue("methodCalls").jsonArray.map { call ->
                        val (name, arguments, id) = call.jsonArray
                        val method = name.jsonPrimitive.content
                        methods += method
                        val submissions = submitted?.let { """{"id": "s1", "undoStatus": "$it"}""" }.orEmpty()
                        val submissionIds = if (submitted == null) "" else "\"s1\""
                        val result =
                            when {
                                method == "EmailSubmission/query" -> {
                                    """["$method", {"queryState": "q", "ids": [$submissionIds], "position": 0}"""
                                }

                                method == "EmailSubmission/get" -> {
                                    """["$method", {"state": "s", "list": [$submissions], "notFound": []}"""
                                }

                                queryError != null && method == "Email/query" -> {
                                    """["error", {"type": "$queryError"}"""
                                }

                                method == "Email/query" -> {
                                    """["$method", {"queryState": "q", "ids": [], "position": 0}"""
                                }

                                // The draft copy a send tidies up is still a draft.
                                method == "Email/get" && "\"d1\"" in arguments.toString() -> {
                                    """["$method", {"state": "e", "list": [{"id": "d1", $RECEIVED, "keywords": {"${'$'}draft": true}}], "notFound": []}"""
                                }

                                method == "Email/get" -> {
                                    """["$method", {"state": "e", "list": [$found], "notFound": []}"""
                                }

                                else -> {
                                    setAnswer(method, arguments.jsonObject)
                                }
                            }
                        "$result, $id]"
                    }
                """{"methodResponses": [${responses.joinToString()}]}"""
            }
        return JmapSendChecker(connections, EmailChangeQueue(connections, InMemoryMailCache(), store = null))
    }

    /** Records an `Email/set` and confirms every update and destroy in it. */
    private fun setAnswer(
        method: String,
        arguments: JsonObject,
    ): String {
        sets += arguments
        val updated =
            arguments["update"]
                ?.jsonObject
                ?.keys
                .orEmpty()
                .joinToString { """"$it": null""" }
        val destroyed = arguments["destroy"]?.toString() ?: "[]"
        return """["$method", {"newState": "n", "updated": {$updated}, "destroyed": $destroyed}"""
    }

    @Test
    fun aCopyThatWentIsTidiedUpAsAfterASend() =
        runTest {
            val check =
                checker(
                    found = """{"id": "e9", $RECEIVED, "keywords": {"${'$'}seen": true}}""",
                ).check(draft, answered, false)
            assertEquals(SendCheck.Sent, check)
            val (destroy, mark) = sets
            assertEquals(listOf("d1"), destroy.destroyed())
            assertTrue("o1" in mark.getValue("update").jsonObject, "The answered message gets its mark")
        }

    @Test
    fun aCopyThatKeptItsDraftMarkIsDestroyedAndCountsAsNotSent() =
        runTest {
            val check =
                checker(
                    found = """{"id": "e9", $RECEIVED, "keywords": {"${'$'}draft": true}}""",
                ).check(draft, answered, false)
            assertEquals(SendCheck.NotSent, check)
            assertEquals(listOf("e9"), sets.single().destroyed())
        }

    @Test
    fun aServerDownForNowIsAskedAgainAndOneWithoutTheFilterLeavesItToTheUser() =
        runTest {
            assertEquals(SendCheck.Unreachable, checker("", queryError = "serverUnavailable").check(draft, null, false))
            assertEquals(
                SendCheck.Unconfirmable,
                checker("", queryError = "unsupportedFilter").check(draft, null, false),
            )
        }

    @Test
    fun aSubmissionOfTheStoredCopyMeansItWentWithoutAskingASearchIndex() =
        runTest {
            val copy = """{"id": "e9", $RECEIVED, "keywords": {"${'$'}draft": true}}"""
            val check = checker(found = copy, submitted = "pending").check(draft, answered, false, storedCopy = "e9")
            assertEquals(SendCheck.Sent, check)
            assertTrue("Email/query" !in methods, "A header search may not know the copy yet")
            assertEquals(listOf("d1"), sets.first().destroyed())
        }

    @Test
    fun aStoredCopyThatKeptItsDraftMarkWithoutASubmissionIsDestroyedAndGoesAgain() =
        runTest {
            val copy = """{"id": "e9", $RECEIVED, "keywords": {"${'$'}draft": true}}"""
            assertEquals(SendCheck.NotSent, checker(found = copy).check(draft, answered, false, storedCopy = "e9"))
            assertEquals(listOf("e9"), sets.first().destroyed())
        }

    @Test
    fun aSendCanceledElsewhereKeepsItsCopyAndDoesNotGoAgain() =
        runTest {
            for (keywords in listOf("""{"${'$'}draft": true}""", "{}")) {
                val copy = """{"id": "e9", $RECEIVED, "keywords": $keywords}"""
                val canceled = checker(found = copy, submitted = "canceled")
                assertEquals(SendCheck.Canceled, canceled.check(draft, answered, false, storedCopy = "e9"))
            }
            assertTrue(sets.isEmpty(), "Nothing is destroyed or marked")
        }

    @Test
    fun aLookupTheServerForbidsLeavesItToTheUser() =
        runTest {
            val engine = stalwartAnswering(SUBMISSION_SESSION) { HttpStatusCode.Forbidden to "" }
            val connections = JmapConnections(JmapClient(engine), adaLogins())
            val checker = JmapSendChecker(connections, EmailChangeQueue(connections, InMemoryMailCache(), store = null))
            assertEquals(SendCheck.Unconfirmable, checker.check(draft, null, false, storedCopy = "e9"))
        }

    @Test
    fun aStoredCopyWithoutItsDraftMarkWentThoughTheServerDroppedItsSubmission() =
        runTest {
            val copy = """{"id": "e9", $RECEIVED, "keywords": {"${'$'}seen": true}}"""
            assertEquals(SendCheck.Sent, checker(found = copy).check(draft, answered, false, storedCopy = "e9"))
        }

    @Test
    fun withNeitherCopyNorSubmissionOnlyTheUserCanTellUnlessTheSendWasWithdrawn() =
        runTest {
            assertEquals(SendCheck.Unconfirmable, checker(found = "").check(draft, answered, false, storedCopy = "e9"))
            assertEquals(SendCheck.NotSent, checker(found = "").check(draft, answered, true, storedCopy = "e9"))
            assertTrue(sets.isEmpty(), "Nothing is destroyed or marked")
        }

    @Test
    fun aWithdrawnSendCancelsTheHoldOfItsStoredCopyAndDestroysIt() =
        runTest {
            val copy = """{"id": "e9", $RECEIVED, "keywords": {}}"""
            val check = checker(found = copy, submitted = "pending").check(draft, answered, true, storedCopy = "e9")
            assertEquals(SendCheck.NotSent, check)
            val (cancel, destroy) = sets
            assertTrue("s1" in cancel.getValue("update").jsonObject)
            assertEquals(listOf("e9"), destroy.destroyed())
        }

    private fun JsonObject.destroyed() = getValue("destroy").jsonArray.strings()

    private companion object {
        const val RECEIVED = """"receivedAt": "2026-10-31T12:00:00Z""""
    }
}
