package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.notifications.data.Alerts
import com.otusfoss.mail.feature.notifications.data.States
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** Services of Ada's account on [server] that show their alerts in [alerts]. */
internal fun TestScope.alertingServices(
    server: FakeMailServer,
    alerts: MailAlerts,
): MailServices {
    val scheduler = StandardTestDispatcher(testScheduler)
    return MailServices(
        logins = adaLogins(),
        stores = MailDeviceStores(alerts = AlertStores(mailStates = States().typed)),
        host = MailPlatform(alerts = alerts),
        io = scheduler,
        createClient = { JmapClient(stalwartLike(STALWART_SESSION, emptyMap(), server::answer, scheduler)) },
    )
}

/** The inbox row of the email [id], which also has the device keep the folders, as the app's inbox does. */
internal suspend fun MailServices.message(id: String): MailMessage =
    mail.messages(MailScope.Inbox, MailQuery()).messages.single { it.emailId == id }

/** What Mail itself does with mail that has an alert showing clears that alert. */
class AlertClearingTest {
    private val server = FakeMailServer(FOLDERS, "${emailAt("m1", 10)}, ${emailAt("m2", 9)}")
    private val alerts = Alerts(setOf(alerted("m1"), alerted("m2")))

    @Test
    fun markingReadClearsTheAlertWithoutAsking() =
        runTest {
            val services = services()
            val message = services.message("m1")
            val asked = server.calls("Email/get").size

            services.writer.mark(listOf(message), MessageFlag.Read, on = true)

            assertEquals(listOf(alerted("m1")), alerts.cleared)
            assertEquals(asked, server.calls("Email/get").size, "The change itself says it was read")
        }

    @Test
    fun movingOutOfTheInboxClearsTheAlert() =
        runTest {
            val services = services()

            services.writer.move(services.message("m1"), "r", leaving = setOf("a"))

            assertEquals(listOf(alerted("m1")), alerts.cleared)
        }

    @Test
    fun changesThatLeaveItUnreadInTheInboxKeepTheAlert() =
        runTest {
            val services = services()
            val message = services.message("m1")

            services.writer.mark(listOf(message), MessageFlag.Flagged, on = true)
            services.writer.setInFolder(message, "r", inFolder = true)
            services.writer.mark(listOf(message), MessageFlag.Read, on = false)

            assertEquals(emptyList(), alerts.cleared)
        }

    @Test
    fun aChangeStillWaitingKeepsTheAlertUntilTheServerHasIt() =
        runTest {
            val services = services()
            val message = services.message("m1")
            server.down = true

            services.writer.mark(listOf(message), MessageFlag.Read, on = true)
            assertEquals(emptyList(), alerts.cleared)

            server.down = false
            services.resumeOutbox()
            assertEquals(listOf(alerted("m1")), alerts.cleared)
        }

    @Test
    fun aRefusedChangeKeepsTheAlert() =
        runTest {
            val services = services()
            val message = services.message("m1")
            server.refusedUpdates = setOf("m1")

            services.writer.mark(listOf(message), MessageFlag.Read, on = true)

            assertEquals(emptyList(), alerts.cleared)
        }

    @Test
    fun openingMailClearsTheAlertsOfMailReadElsewhere() =
        runTest {
            server.update("m2") { it.at("keywords/\$seen", JsonPrimitive(true)) }

            services().clearHandledAlerts()

            assertEquals(listOf(alerted("m2")), alerts.cleared)
        }

    private fun TestScope.services() = alertingServices(server, alerts)

    private fun alerted(id: String) = AlertedMail(ADA_LOGIN.id, id)

    private companion object {
        const val FOLDERS =
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "r", "name": "Archive", "role": "archive"}"""
    }
}
