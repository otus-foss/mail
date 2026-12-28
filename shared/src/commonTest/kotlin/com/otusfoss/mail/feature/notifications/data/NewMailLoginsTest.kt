package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** A check of two accounts, of which one is slow or goes away. */
class NewMailLoginsTest {
    private val work = JmapLogin("work", ADA_LOGIN.sessionUrl, ADA_LOGIN.username, "Work")
    private val states = States(mapOf("ada" to "e1", "work" to "w1"))
    private val alerts = Alerts()

    @Test
    fun aSlowServerDoesNotHoldBackTheOtherAccountsAlert() =
        runTest {
            val adaShown = CompletableDeferred<Unit>()
            var releasedByAda = false
            val connections =
                adaConnections(store = adaLogins(work)) {
                    if ("\"w1\"" !in it) return@adaConnections oneNewMail(it)
                    releasedByAda = withTimeoutOrNull(ANSWERS_AFTER) { adaShown.await() } != null
                    """{"methodResponses": [["error", {"type": "serverFail"}, "c0"]]}"""
                }
            val watched =
                object : MailAlerts by alerts {
                    override fun show(mail: List<NewMail>) {
                        alerts.show(mail)
                        adaShown.complete(Unit)
                    }
                }
            newMailChecker(connections, states).check(watched)
            assertTrue(releasedByAda, "Ada's alert waited for the other server")
            assertEquals(mapOf("ada" to "e2", "work" to "w1"), states.saved)
        }

    @Test
    fun aServerThatKeepsSayingThereIsMoreStartsAgainSoon() =
        runTest {
            var now = Instant.parse("2026-10-14T08:00:00Z")
            var page = 0
            val connections =
                adaConnections {
                    if ("Email/changes" in it) {
                        now += PAGE_TAKES
                        page++
                        """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "p$page",
                           "hasMoreChanges": true, "created": []}, "c0"]]}"""
                    } else {
                        """{"methodResponses": [["Email/get", {"state": "e9", "list": []}, "c0"]]}"""
                    }
                }
            val ada = States(mapOf("ada" to "e1"))
            JmapNewMailChecker(connections, Mailboxes(InMemoryMailCache()), ada.typed, now = { now }).check(alerts)
            assertEquals(mapOf("ada" to "e9"), ada.saved)
            assertEquals(4, page, "Pages of 20 seconds, for a minute")
        }

    @Test
    fun anAccountThatChangesUnderItsCheckStopsOnlyItsOwn() =
        runTest {
            val connections =
                adaConnections(store = adaLogins(work)) {
                    if ("\"w1\"" in it) throw CancellationException("Account changed") else oneNewMail(it)
                }
            newMailChecker(connections, states).check(alerts)
            assertEquals(listOf("ada"), alerts.shown.map { it.loginId })
            assertEquals(mapOf("ada" to "e2", "work" to "w1"), states.saved)
        }

    @Test
    fun moreNewMailThanOneGetTakesIsReadInBatches() =
        runTest {
            val core = "urn:ietf:params:jmap:core"
            val small = STALWART_SESSION.replace("\"$core\": {}", "\"$core\": {\"maxObjectsInGet\": 2}")
            val asked = mutableListOf<String>()
            checkMail(states, alerts, session = small) { body ->
                if ("Email/changes" in body) {
                    """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "e2",
                       "hasMoreChanges": false, "created": ["m1", "m2", "m3"]}, "c0"]]}"""
                } else {
                    val ids = listOf("m1", "m2", "m3").filter { "\"$it\"" in body }
                    asked += ids.joinToString()
                    val found = ids.joinToString { emailJson(it, "i", "{}") }
                    val first = "Mailbox/get" in body
                    val folders = """["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],"""
                    """{"methodResponses": [${if (first) folders else ""}
                       ["Email/get", {"state": "e2", "list": [$found]}, "${if (first) "c1" else "c0"}"]]}"""
                }
            }
            assertEquals(listOf("m1, m2", "m3"), asked)
            assertEquals(listOf("m1", "m2", "m3"), alerts.shown.map { it.emailId })
        }

    private fun oneNewMail(body: String): String =
        if ("Email/changes" in body) {
            """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "e2",
               "hasMoreChanges": false, "created": ["m1"]}, "c0"]]}"""
        } else {
            """{"methodResponses": [
               ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
               ["Email/get", {"state": "e2", "list": [${emailJson("m1", "i", "{}")}]}, "c1"]]}"""
        }

    private companion object {
        /** How long the slow server takes to answer, unless Ada's alert shows first. */
        val ANSWERS_AFTER = 5.seconds
        val PAGE_TAKES = 20.seconds
    }
}
