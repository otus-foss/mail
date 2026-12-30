package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.SUBMISSION_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeSource

class JmapNewMailCheckerTest {
    @Test
    fun theFirstCheckOnlyRemembersTheState() =
        runTest {
            val states = States()
            val shown =
                checkMail(states) {
                    assertTrue("\"ids\":[]" in it, it)
                    """{"methodResponses": [["Email/get", {"state": "e1", "list": []}, "c0"]]}"""
                }
            assertEquals(emptyList(), shown)
            assertEquals(mapOf("ada" to "e1"), states.saved)
        }

    @Test
    fun onlyUnreadInboxMailIsShown() =
        runTest {
            val states = States(mapOf("ada" to "e1"))
            val shown =
                checkMail(states) { body ->
                    if ("Email/changes" in body) {
                        assertTrue("\"sinceState\":\"e1\"" in body, body)
                        """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "e2",
                           "hasMoreChanges": false, "created": ["m1", "m2", "m3", "m4"], "updated": ["m0"]}, "c0"]]}"""
                    } else {
                        assertTrue("\"ids\":[\"m1\",\"m2\",\"m3\",\"m4\"]" in body, body)
                        """{"methodResponses": [
                           ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}, {"id": "a", "role": "archive"}]}, "c0"],
                           ["Email/get", {"state": "e2", "list": [
                             ${emailJson("m1", "i", "{}", "Grace")},
                             ${emailJson("m2", "i", "{\"\$seen\": true}")},
                             ${emailJson("m3", "a", "{}")},
                             ${emailJson("m4", "i", "{\"\$draft\": true}")}]}, "c1"]]}"""
                    }
                }
            assertEquals(
                listOf(
                    NewMail("ada", "m1", "Grace", "Hello m1", "Preview", Instant.parse("2026-10-14T08:00:00Z"))
                        .copy(mailboxRoles = setOf(MailboxRole.Inbox, MailboxRole.Archive)),
                ),
                shown,
            )
            assertEquals(mapOf("ada" to "e2"), states.saved)
        }

    @Test
    fun aSenderWithoutANameShowsTheAddressAndAnAccountThatSendsCanReply() =
        runTest {
            val shown =
                checkMail(States(mapOf("ada" to "e1")), session = SUBMISSION_SESSION) { body ->
                    if ("Email/changes" in body) {
                        """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "e2",
                           "hasMoreChanges": false, "created": ["m1"]}, "c0"]]}"""
                    } else {
                        """{"methodResponses": [
                           ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
                           ["Email/get", {"state": "e2", "list": [${emailJson("m1", "i", "{}", null)}]}, "c1"]]}"""
                    }
                }
            assertEquals("grace@example.org", shown.single().sender)
            assertTrue(shown.single().canSend)
        }

    @Test
    fun aForgottenStateStartsAgainWithoutOldMail() =
        runTest {
            val states = States(mapOf("ada" to "old"))
            val shown =
                checkMail(states) { body ->
                    if ("Email/changes" in body) {
                        """{"methodResponses": [["error", {"type": "cannotCalculateChanges"}, "c0"]]}"""
                    } else {
                        """{"methodResponses": [["Email/get", {"state": "e9", "list": []}, "c0"]]}"""
                    }
                }
            assertEquals(emptyList(), shown)
            assertEquals(mapOf("ada" to "e9"), states.saved)
        }

    @Test
    fun aFailedLoginKeepsItsState() =
        runTest {
            val states = States(mapOf("ada" to "e1"))
            val shown = checkMail(states) { """{"methodResponses": [["error", {"type": "serverFail"}, "c0"]]}""" }
            assertEquals(emptyList(), shown)
            assertEquals(mapOf("ada" to "e1"), states.saved)
        }

    @Test
    fun unreadableLoginsLeaveEveryStateAsItIs() =
        runTest {
            val states = States(mapOf("ada" to "e1"))
            val alerts = Alerts()
            newMailChecker(adaConnections(store = lockedLogins()), states).check(alerts)
            assertEquals(emptyList(), alerts.shown)
            assertEquals(mapOf("ada" to "e1"), states.saved)
        }

    @Test
    fun bccAndListMailNamesTheAddressItWasDeliveredTo() =
        runTest {
            val shown =
                checkMail(States(mapOf("ada" to "e1"))) { body ->
                    if ("Email/changes" in body) {
                        """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "e2",
                           "hasMoreChanges": false, "created": ["m1"]}, "c0"]]}"""
                    } else {
                        assertTrue("header:Delivered-To:asAddresses:all" in body, body)
                        val headers =
                            """{"to": [{"email": "list@lists.example.org"}],
                               "header:Delivered-To:asAddresses:all": [[{"email": "ada+news@example.org"}],
                                 [{"email": "forged@example.org"}]],
                               "header:X-Original-To:asAddresses:all": [[{"email": "news@example.org"}]], "id""""
                        val delivered = emailJson("m1", "i", "{}").replace("{\"id\"", headers)
                        """{"methodResponses": [
                           ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
                           ["Email/get", {"state": "e2", "list": [$delivered]}, "c1"]]}"""
                    }
                }
            assertEquals(
                listOf("list@lists.example.org", "ada+news@example.org", "news@example.org"),
                shown.single().recipients,
            )
        }

    @Test
    fun mailInAMutedConversationIsNotShown() =
        runTest {
            val states = States(mapOf("ada" to "e1"))
            val shown =
                checkMail(states) { body ->
                    if ("Email/changes" in body) {
                        """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "e2",
                           "hasMoreChanges": false, "created": ["m1", "m2"]}, "c0"]]}"""
                    } else {
                        assertTrue("\"Thread/get\"" in body, body)
                        """{"methodResponses": [
                           ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
                           ["Email/get", {"state": "e2", "list": [
                             ${emailJson("m1", "i", "{}").replace("{\"id\"", "{\"threadId\": \"loud\", \"id\"")},
                             ${emailJson(
                            "m2",
                            "i",
                            "{}",
                        ).replace("{\"id\"", "{\"threadId\": \"quiet\", \"id\"")}]}, "c1"],
                           ["Thread/get", {"state": "t", "list": [{"id": "loud", "emailIds": ["m1"]},
                             {"id": "quiet", "emailIds": ["old", "m2"]}]}, "c2"],
                           ["Email/get", {"state": "e2", "list": [
                             {"id": "m1", "threadId": "loud", "keywords": {}, "receivedAt": "2026-10-14T08:00:00Z"},
                             {"id": "old", "threadId": "quiet", "keywords": {"${'$'}muted": true}, "receivedAt": "2026-10-01T08:00:00Z"},
                             {"id": "m2", "threadId": "quiet", "keywords": {}, "receivedAt": "2026-10-14T08:00:00Z"}]}, "c3"]]}"""
                    }
                }
            assertEquals(listOf("m1"), shown.map { it.emailId })
        }

    @Test
    fun mailReadOrDeletedElsewhereLosesItsAlert() =
        runTest {
            val alerts = Alerts(listOf("m1", "m2", "m3", "m4").map { AlertedMail("ada", it) }.toSet())
            checkMail(States(mapOf("ada" to "e1")), alerts) { body ->
                if ("Email/changes" in body) {
                    """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "e2",
                       "hasMoreChanges": false, "updated": ["m1", "m2", "m5"], "destroyed": ["m3"]}, "c0"]]}"""
                } else {
                    assertTrue("\"ids\":[\"m1\",\"m2\",\"m3\"]" in body, body)
                    """{"methodResponses": [
                       ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
                       ["Email/get", {"state": "e2", "notFound": ["m3"], "list": [
                         ${emailJson("m1", "i", "{\"\$seen\": true}")}, ${emailJson("m2", "i", "{}")}]}, "c1"]]}"""
                }
            }
            assertEquals(listOf("m1", "m3"), alerts.cleared.map { it.emailId })
        }

    @Test
    fun aForgottenStateLooksAtEveryAlert() =
        runTest {
            val alerts = Alerts(setOf(AlertedMail("ada", "m1"), AlertedMail("ada", "m2")))
            checkMail(States(mapOf("ada" to "old")), alerts) { body ->
                when {
                    "Email/changes" in body -> {
                        """{"methodResponses": [["error", {"type": "cannotCalculateChanges"}, "c0"]]}"""
                    }

                    "Mailbox/get" in body -> {
                        """{"methodResponses": [
                           ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
                           ["Email/get", {"state": "e9", "list": [${emailJson(
                            "m1",
                            "a",
                            "{}",
                        )}, ${emailJson("m2", "i", "{}")}]}, "c1"]]}"""
                    }

                    else -> {
                        """{"methodResponses": [["Email/get", {"state": "e9", "list": []}, "c0"]]}"""
                    }
                }
            }
            assertEquals(listOf(AlertedMail("ada", "m1")), alerts.cleared)
        }

    @Test
    fun aSlowAccountHoldsBackNoOtherAlerts() =
        runTest {
            val states = States(mapOf("ada" to "e1", "soon" to "s1", "slow" to "w1"))
            val alerts = Alerts()
            var beforeSlow = 0 to emptyList<String>()

            threeAccounts(states, alerts) {
                delay(10.seconds)
                beforeSlow = alerts.rings to alerts.shown.map { it.loginId }
            }.check(alerts)

            assertEquals(1 to listOf("ada", "soon"), beforeSlow, "Answers half a second apart ring once")
            assertEquals(listOf("ada", "soon", "slow"), alerts.shown.map { it.loginId })
            assertEquals(mapOf("ada" to "e2", "soon" to "e2", "slow" to "e2"), states.saved)
        }

    @Test
    fun aCheckCutShortKeepsWhatItAlreadyPosted() =
        runTest {
            val states = States(mapOf("ada" to "e1", "soon" to "s1", "slow" to "w1"))
            val alerts = Alerts()
            lateinit var check: Job
            val checker =
                threeAccounts(states, alerts) {
                    delay(10.seconds)
                    // The states are written on a real thread; busy waiting holds virtual time still.
                    val patience = TimeSource.Monotonic.markNow() + 2.seconds
                    while (states.saved["ada"] != "e2" && patience.hasNotPassedNow()) {}
                    check.cancel()
                    awaitCancellation()
                }

            check = launch { checker.check(alerts) }
            check.join()

            assertEquals(listOf("ada", "soon"), alerts.shown.map { it.loginId })
            assertEquals(mapOf("ada" to "e2", "soon" to "e2", "slow" to "w1"), states.saved)
        }

    /** Ada answers at once, `soon` half a second later, and `slow` only after [wait]. */
    private fun TestScope.threeAccounts(
        states: States,
        alerts: Alerts,
        wait: suspend () -> Unit,
    ): JmapNewMailChecker {
        val logins = adaLogins(ADA_LOGIN.copy(id = "soon"), ADA_LOGIN.copy(id = "slow"))
        val dispatcher = StandardTestDispatcher(testScheduler)
        val server =
            stalwartLike(STALWART_SESSION, emptyMap(), api = { body ->
                when {
                    "\"sinceState\":\"s1\"" in body -> delay(500.milliseconds)
                    "\"sinceState\":\"w1\"" in body -> wait()
                }
                if ("Email/changes" in body) {
                    """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "e2",
                       "hasMoreChanges": false, "created": ["m1"]}, "c0"]]}"""
                } else {
                    """{"methodResponses": [
                       ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
                       ["Email/get", {"state": "e2", "list": [${emailJson("m1", "i", "{}")}]}, "c1"]]}"""
                }
            }, dispatcher = dispatcher)
        val connections = JmapConnections(JmapClient(server), logins, dispatcher)
        return newMailChecker(connections, states)
    }
}
