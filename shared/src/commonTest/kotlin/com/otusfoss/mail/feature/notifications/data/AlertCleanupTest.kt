package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.connections
import com.otusfoss.mail.testing.emailAt
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Alerts of mail handled elsewhere go without a new-mail check, as when Mail comes on screen. Each
 * test builds its checker anew, so only the alerts the system shows carry over, as after Mail was
 * closed.
 */
class AlertCleanupTest {
    private val server = FakeMailServer(FOLDERS, (1..4).joinToString { emailAt("m$it", it, box = "i") })
    private val states = States(mapOf(ADA_LOGIN.id to "e0"))
    private val alerts = Alerts((1..4).map { alerted("m$it") }.toSet())

    @Test
    fun mailReadMovedOrDeletedElsewhereLosesItsAlert() =
        runTest {
            markRead("m1", read = true)
            server.update("m2") { it.at("mailboxIds/i", JsonNull).at("mailboxIds/r", JsonPrimitive(true)) }
            server.destroy("m3")

            checker().clearHandled(alerts)

            assertEquals(listOf("m1", "m2", "m3"), alerts.cleared.map { it.emailId })
            assertEquals(setOf(alerted("m4")), alerts.showing())
            assertEquals(emptyList(), alerts.shown)
            assertEquals(mapOf(ADA_LOGIN.id to "e0"), states.saved, "The next check still reads these changes")
        }

    @Test
    fun mailMarkedUnreadAgainGetsNoAlertBack() =
        runTest {
            markRead("m1", read = true)
            checker().clearHandled(alerts)
            markRead("m1", read = false)

            checker().clearHandled(alerts)
            checker().check(alerts)

            assertEquals(listOf(alerted("m1")), alerts.cleared)
            assertEquals(emptyList(), alerts.shown)
        }

    @Test
    fun nothingIsAskedWhileNoAlertShows() =
        runTest {
            checker().clearHandled(Alerts())

            assertEquals(emptyList(), server.bodies)
        }

    @Test
    fun anUnreachableServerKeepsTheAlerts() =
        runTest {
            markRead("m1", read = true)
            server.down = true

            checker().clearHandled(alerts)

            assertEquals(emptyList(), alerts.cleared)
        }

    @Test
    fun aCheckWithoutASavedStateLooksAtTheShowingAlerts() =
        runTest {
            markRead("m1", read = true)
            val lost = States()

            newMailChecker(server.connections(adaLogins()), lost).check(alerts)

            assertEquals(listOf(alerted("m1")), alerts.cleared)
            assertEquals(mapOf(ADA_LOGIN.id to "e1"), lost.saved)
        }

    @Test
    fun theSameEmailIdInTwoAccountsIsJudgedByEachAccount() =
        runTest {
            val work = JmapLogin("work", ADA_LOGIN.sessionUrl, ADA_LOGIN.username, "Work")
            val showing = Alerts(setOf(alerted("m1"), alerted("m2"), AlertedMail(work.id, "m1")))
            val connections =
                adaConnections(store = adaLogins(work)) { body ->
                    // Only Ada has two alerts, so the ids asked for say whose request this is.
                    val adas = "[\"m1\",\"m2\"]" in body
                    val keywords = if (adas) "{\"\$seen\": true}" else "{}"
                    """{"methodResponses": [
                       ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
                       ["Email/get", {"state": "e2", "list": [
                         ${emailJson("m1", "i", keywords)}, ${emailJson("m2", "i", "{}")}]}, "c1"]]}"""
                }

            JmapNewMailChecker(connections, Mailboxes(InMemoryMailCache()), states.typed).clearHandled(showing)

            assertEquals(listOf(alerted("m1")), showing.cleared)
        }

    @Test
    fun alertedMailListedAsCreatedIsLookedAtToo() =
        runTest {
            // A check posted the alert, then the process died before it saved the new state.
            val showing = Alerts(setOf(alerted("m1")))
            checkMail(States(mapOf(ADA_LOGIN.id to "e1")), showing) { body ->
                if ("Email/changes" in body) {
                    """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "e2",
                       "hasMoreChanges": false, "created": ["m1"]}, "c0"]]}"""
                } else {
                    val folders = """["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],"""
                    val first = "Mailbox/get" in body
                    """{"methodResponses": [${if (first) folders else ""}
                       ["Email/get", {"state": "e2", "list": [${emailJson("m1", "i", "{\"\$seen\": true}")}]},
                       "${if (first) "c1" else "c0"}"]]}"""
                }
            }

            assertEquals(listOf(alerted("m1")), showing.cleared)
            assertEquals(emptyList(), showing.shown)
        }

    private fun checker() = newMailChecker(server.connections(adaLogins()), states)

    private fun markRead(
        id: String,
        read: Boolean,
    ) = server.update(id) { it.at("keywords/\$seen", if (read) JsonPrimitive(true) else JsonNull) }

    private fun alerted(id: String) = AlertedMail(ADA_LOGIN.id, id)

    private companion object {
        const val FOLDERS =
            """{"id": "i", "name": "Inbox", "role": "inbox"}, {"id": "r", "name": "Archive", "role": "archive"}"""
    }
}
