package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.messages.presentation.MailEdits
import com.otusfoss.mail.core.messages.presentation.MoveToasts
import com.otusfoss.mail.core.settings.domain.InboxContents
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.notifications.data.Alerts
import com.otusfoss.mail.feature.notifications.data.States
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.reminder
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

/** Posting and clearing wait for each other, so no caller does either on its own thread. */
class AlertThreadTest {
    private val server =
        FakeMailServer(
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "r", "name": "Archive", "role": "archive"}""",
            emailAt("m1", 10),
        )

    @Test
    fun aReminderPostsOffTheCallersThread() =
        runTest {
            val (services, alerts) = services()

            services.remind()

            assertEquals(listOf("clear", "show"), alerts.calls)
        }

    @Test
    fun mailHandledElsewhereIsClearedOffTheCallersThread() =
        runTest {
            val (services, alerts) = services()
            services.remind()
            server.update("m1") { it.at("mailboxIds/a", JsonNull).at("mailboxIds/r", JsonPrimitive(true)) }

            services.clearHandledAlerts()

            assertEquals("clear", alerts.calls.last())
            assertEquals(emptySet(), alerts.showing())
        }

    @Test
    fun mailMovedInMailIsClearedOffTheCallersThread() =
        runTest {
            val (services, alerts) = services()
            services.remind()

            services.writer.move(services.message("m1"), "r", leaving = setOf("a"))

            assertEquals("clear", alerts.calls.last())
            assertEquals(emptySet(), alerts.showing())
        }

    @Test
    fun aRemovedAccountIsClearedOffTheCallersThread() =
        runTest {
            val (services, alerts) = services()
            services.remind()

            services.accounts.remove(ADA_LOGIN.id)

            assertEquals("forget", alerts.calls.last())
        }

    private suspend fun MailServices.remind() {
        reminders.kept.set(reminder("m1", Clock.System.now() - 1.minutes))
        reminders.check()
    }

    private fun TestScope.services(): Pair<MailServices, Watched> {
        val scheduler = StandardTestDispatcher(testScheduler)
        val background = Background(scheduler)
        val alerts = Watched { background.running }
        val services =
            MailServices(
                logins = adaLogins(),
                stores = MailDeviceStores(alerts = AlertStores(mailStates = States().typed)),
                host = MailPlatform(alerts = alerts),
                io = background,
                createClient = { JmapClient(stalwartLike(STALWART_SESSION, emptyMap(), server::answer, scheduler)) },
            )
        return services to alerts
    }

    /** Stands for the background threads: [running] while work of theirs runs. */
    private class Background(
        private val on: CoroutineDispatcher,
    ) : CoroutineDispatcher() {
        var running = false
            private set

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) = on.dispatch(
            context,
            Runnable {
                running = true
                try {
                    block.run()
                } finally {
                    running = false
                }
            },
        )
    }

    /** The alerts, each post and clear of which must come from the background. */
    private class Watched(
        private val device: Alerts = Alerts(),
        private val inBackground: () -> Boolean,
    ) : MailAlerts {
        val calls = mutableListOf<String>()

        override fun showing(): Set<AlertedMail> = device.showing()

        override fun show(mail: List<NewMail>) {
            note("show")
            device.show(mail)
        }

        override fun clear(mail: List<AlertedMail>) {
            note("clear")
            device.clear(mail)
        }

        override fun forget(loginId: String) {
            note("forget")
        }

        private fun note(call: String) {
            assertTrue(inBackground(), "$call ran on the caller's thread")
            calls += call
        }
    }
}
