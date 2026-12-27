package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.testing.FakeChangeLog
import com.otusfoss.mail.testing.answerEach
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A check reads every page of `Email/changes`, so a large sync elsewhere still alerts the newest mail. */
class NewMailChangePagesTest {
    @Test
    fun newMailAfterSixHundredUpdatesIsAlerted() =
        runTest {
            val states = States(mapOf("ada" to "s0"))
            val shown =
                checkMail(states) { body ->
                    val page =
                        Regex("\"sinceState\":\"s(\\d+)\"")
                            .find(body)
                            ?.groupValues
                            ?.get(1)
                            ?.toInt()
                    when {
                        page == null -> {
                            """{"methodResponses": [
                               ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
                               ["Email/get", {"state": "s7", "list": [${emailJson("new", "i", "{}")}]}, "c1"]]}"""
                        }

                        page < 6 -> {
                            val updated = (0 until 100).joinToString { "\"u$page-$it\"" }
                            """{"methodResponses": [["Email/changes", {"oldState": "s$page", "newState": "s${page + 1}",
                               "hasMoreChanges": true, "updated": [$updated]}, "c0"]]}"""
                        }

                        else -> {
                            """{"methodResponses": [["Email/changes", {"oldState": "s6", "newState": "s7",
                               "hasMoreChanges": false, "created": ["new"]}, "c0"]]}"""
                        }
                    }
                }
            assertEquals(listOf("new"), shown.map { it.emailId })
            assertEquals(mapOf("ada" to "s7"), states.saved)
        }

    @Test
    fun changesThatNeverEndStartAgainFromNow() =
        runTest {
            val states = States(mapOf("ada" to "s0"))
            val shown =
                checkMail(states) { body ->
                    if ("Email/changes" in body) {
                        """{"methodResponses": [["Email/changes", {"oldState": "s0", "newState": "s0",
                           "hasMoreChanges": true, "created": ["old"]}, "c0"]]}"""
                    } else {
                        """{"methodResponses": [["Email/get", {"state": "e9", "list": []}, "c0"]]}"""
                    }
                }
            assertEquals(emptyList(), shown.map { it.emailId })
            assertEquals(mapOf("ada" to "e9"), states.saved)
        }

    @Test
    fun aLoginTooFarBehindStillClearsTheAlertsOfReadMail() =
        runTest {
            val alerts = Alerts(setOf(AlertedMail("ada", "m1"), AlertedMail("ada", "m2")))
            checkMail(States(mapOf("ada" to "s0")), alerts) { body ->
                when {
                    "Email/changes" in body -> {
                        """{"methodResponses": [["Email/changes", {"oldState": "s0", "newState": "s0",
                           "hasMoreChanges": true}, "c0"]]}"""
                    }

                    "Mailbox/get" in body -> {
                        """{"methodResponses": [
                           ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
                           ["Email/get", {"state": "e9", "list": [
                             ${emailJson("m1", "i", "{\"\$seen\": true}")}, ${emailJson("m2", "i", "{}")}]}, "c1"]]}"""
                    }

                    else -> {
                        """{"methodResponses": [["Email/get", {"state": "e9", "list": []}, "c0"]]}"""
                    }
                }
            }
            assertEquals(listOf(AlertedMail("ada", "m1")), alerts.cleared)
            assertEquals(emptyList(), alerts.shown)
        }

    @Test
    fun theNewestOfThousandsAreAlertedAfterTwoRequests() =
        runTest {
            val log = FakeChangeLog(size = 5_000)
            val states = States(mapOf("ada" to "s0"))
            var requests = 0
            val shown =
                checkMail(states) { body ->
                    requests++
                    log.answer(body) ?: mailIn(body)
                }
            assertEquals((4_951..5_000).map { "m$it" }, shown.map { it.emailId })
            assertEquals(mapOf("ada" to "s5000"), states.saved)
            assertEquals(2, requests)
        }

    /** Answers a request [body] for folders and mails, which come back unread. */
    private fun mailIn(body: String): String =
        answerEach(body) { method, arguments, _ ->
            when (method) {
                "Mailbox/get" -> """{"state": "b1", "list": [{"id": "i", "role": "inbox"}]}"""
                "Email/get" -> """{"state": "s1", "list": [${arguments.askedMails()}]}"""
                else -> """{"state": "t1", "list": []}"""
            }
        }

    private fun JsonObject.askedMails(): String {
        // The members of a thread are asked for by reference, and no thread is listed.
        val ids = (this["ids"] as? JsonArray).orEmpty().map { it.jsonPrimitive.content }
        assertTrue(ids.size <= 50, "asked for ${ids.size} mails")
        return ids.joinToString { id -> emailJson(id, "i", "{}") }
    }
}
