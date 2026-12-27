package com.otusfoss.mail.app

import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.feature.notifications.data.Alerts
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.reminder
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The alert of a reminder, whose mail was read long before it came back. */
class ReminderAlertClearingTest {
    private val server = FakeMailServer(FOLDERS, "${emailAt("m1", 10)}, ${emailAt("m2", 9)}")
    private val alerts = Alerts()
    private val shown = setOf(AlertedMail(ADA_LOGIN.id, "m1"))
    private val lunch = reminder("m1", Instant.parse("2026-10-16T12:00:00Z"))

    @Test
    fun aReminderWhoseLoginIsNoLongerSavedGoesAtTheNextCheck() =
        runTest {
            val services = alertingServices(server, alerts)
            services.reminders.kept.set(reminder("m1", lunch.at, loginId = "gone"))

            services.reminders.check()

            assertEquals(
                emptyList(),
                services.reminders.kept
                    .load()
                    .values
                    .toList(),
            )
        }

    @Test
    fun staysWhileItsMailIsOnlyRead() =
        runTest {
            val services = reminded()

            services.clearHandledAlerts()
            services.newMail().check(alerts)
            services.writer.mark(listOf(services.message("m1")), MessageFlag.Read, on = false)
            services.writer.mark(listOf(services.message("m1")), MessageFlag.Read, on = true)

            assertEquals(shown, alerts.showing())
        }

    @Test
    fun goesOnceItsMailIsMovedElsewhere() =
        runTest {
            val services = reminded()
            server.update("m1") { it.at("mailboxIds/a", JsonNull).at("mailboxIds/r", JsonPrimitive(true)) }

            services.clearHandledAlerts()

            assertEquals(emptySet(), alerts.showing())
        }

    @Test
    fun goesOnceItsMailIsDeleted() =
        runTest {
            val services = reminded()
            server.destroy("m1")

            services.clearHandledAlerts()

            assertEquals(emptySet(), alerts.showing())
        }

    @Test
    fun goesOnceItsMailIsMovedInMail() =
        runTest {
            val services = reminded()

            services.writer.move(services.message("m1"), "r", leaving = setOf("a"))

            assertEquals(emptySet(), alerts.showing())
        }

    @Test
    fun staysForMailThatWasFiledBeforeItCameBack() =
        runTest {
            server.update("m1") { it.at("mailboxIds/a", JsonNull).at("mailboxIds/r", JsonPrimitive(true)) }

            reminded().clearHandledAlerts()

            assertEquals(shown, alerts.showing())
        }

    @Test
    fun anOpenedReminderIsLikeOtherMail() =
        runTest {
            val services = reminded()
            services.reminders.kept.change(lunch.mail) { it.copy(back = it.back?.copy(opened = true)) }

            services.clearHandledAlerts()

            assertEquals(emptySet(), alerts.showing())
        }

    /** Services after the reminder of the read mail m1 came due and showed its alert. */
    private suspend fun TestScope.reminded(): MailServices {
        server.update("m1") { it.at("keywords/\$seen", JsonPrimitive(true)) }
        val services = alertingServices(server, alerts)
        services.reminders.kept.set(lunch)
        services.reminders.check()
        assertEquals(shown, alerts.showing())
        return services
    }

    private companion object {
        const val FOLDERS =
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "r", "name": "Archive", "role": "archive"}"""
    }
}
