package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.testing.FakeChangeLog
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.answerEach
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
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

    @Test
    fun aLoginOverTenThousandChangesBehindIsAlertedItsNewestOnceThoughTheFirstTryDrops() =
        runTest {
            val log = FakeChangeLog(size = 20_001)
            val states = States(mapOf("ada" to "s0"))
            val alerts = Alerts()
            var requests = 0
            // The connection is gone after 10,000 changes are read.
            var lostAfter = 2
            val check: suspend () -> Unit = {
                checkMail(states, alerts) { body ->
                    if (++requests > lostAfter) throw IOException("lost")
                    log.answer(body) ?: mailIn(body)
                }
            }
            check()
            assertEquals(emptyList(), alerts.shown)
            assertEquals(mapOf("ada" to "s0"), states.saved)
            requests = 0
            lostAfter = Int.MAX_VALUE
            check()
            assertEquals((19_952..20_001).map { "m$it" }, alerts.shown.map { it.emailId })
            assertEquals(mapOf("ada" to "s20001"), states.saved)
            // Five pages of changes and one request for the mail.
            assertEquals(6, requests)
            check()
            assertEquals(50, alerts.shown.size)
        }

    @Test
    fun aServerThatAllowsFewMailsARequestStillAlertsAndClears() =
        runTest {
            val log = FakeChangeLog(size = 60)
            val alerts = Alerts((1..30).map { AlertedMail("ada", "m$it") }.toSet())
            val session = STALWART_SESSION.replace("$CORE: {}", "$CORE: {\"maxObjectsInGet\": 20}")
            checkMail(States(mapOf("ada" to "s0")), alerts, session) { body ->
                log.answer(body)
                    ?: mailIn(body, read = setOf("m1", "m30"), most = 20)
            }
            // The newest 50, in requests of 20, but for the one that was read.
            assertEquals(((11..60) - 30).map { "m$it" }, alerts.shown.map { it.emailId })
            assertEquals(listOf("m1", "m30"), alerts.cleared.map { it.emailId })
        }

    /** Answers a request [body] for folders and mails, which come back unread but for those in [read]. */
    private fun mailIn(
        body: String,
        read: Set<String> = emptySet(),
        most: Int = 50,
    ): String =
        answerEach(body) { method, arguments, _ ->
            when (method) {
                "Mailbox/get" -> """{"state": "b1", "list": [{"id": "i", "role": "inbox"}]}"""
                "Email/get" -> """{"state": "s1", "list": [${arguments.askedMails(read, most)}]}"""
                else -> """{"state": "t1", "list": []}"""
            }
        }

    private fun JsonObject.askedMails(
        read: Set<String>,
        most: Int,
    ): String {
        // The members of a thread are asked for by reference, and no thread is listed.
        val ids = (this["ids"] as? JsonArray).orEmpty().map { it.jsonPrimitive.content }
        assertTrue(ids.size <= most, "asked for ${ids.size} mails")
        return ids.joinToString { id -> emailJson(id, "i", if (id in read) "{\"\$seen\": true}" else "{}") }
    }

    private companion object {
        const val CORE = "\"urn:ietf:params:jmap:core\""
    }
}
