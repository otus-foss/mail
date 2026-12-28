package com.otusfoss.mail.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.dates.data.testSuffixes
import com.otusfoss.mail.core.mail.Keywords
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.reminder
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val CREATED =
    """{"methodResponses": [["Email/set", {"newState": "e2", "created": {"draft": {"id": "e9"}}}, "c0"]]}"""

@OptIn(ExperimentalCoroutinesApi::class)
class MessageOpensTest {
    private val server =
        FakeMailServer(
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "d", "name": "Drafts", "role": "drafts"}""",
        )

    @BeforeTest
    fun setMain() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    /** A server that also stores, as e9, the draft the app creates. */
    private fun answer(body: String): String {
        if (server.down || "\"create\"" !in body) return server.answer(body)
        val email = Json.parseToJsonElement(emailAt("e9", 10, "d")).jsonObject
        server.add(email.at("keywords/${Keywords.DRAFT}", JsonPrimitive(true)).toString())
        return CREATED
    }

    @Test
    fun anAlertPostedBeforeTheDraftWasUploadedStillOpensIt() =
        runTest {
            val services =
                MailServices(
                    adaLogins(),
                    // A JVM test has no main thread.
                    main = Dispatchers.Unconfined,
                    domains = testSuffixes(),
                    createClient = { JmapClient(stalwartLike { answer(it) }) },
                )
            val states =
                MailStates(
                    services,
                    SharedSettings(),
                    backgroundScope,
                    MailBehaviorState(),
                    { MailScopeChoice.All },
                    {},
                ) {
                    error("no dates")
                }
            server.down = true
            val local = services.drafts.save(Draft(ADA_LOGIN.id, subject = "Hello")).getOrThrow()
            services.reminders.kept.set(reminder(local, Clock.System.now() - 1.minutes).copy(draft = true))
            services.reminders.check()
            server.down = false
            services.drafts.flush()

            backgroundScope.launch(Dispatchers.Default) {
                MessageOpens(states).open(MessageRequest(AlertedMail(ADA_LOGIN.id, local), reply = false))
            }

            withContext(Dispatchers.Default) {
                withTimeout(10.seconds) {
                    // No screen is there to apply the state writes.
                    while (states.requests.row == null) {
                        Snapshot.sendApplyNotifications()
                        delay(10)
                    }
                }
            }
            val toasts =
                services.moveToasts.toasts.messages
                    .map { it.text }
            assertTrue(toasts.isEmpty(), "Nothing says the draft left the inbox: $toasts")
        }

    @Test
    fun aReplyFromAnOlderNotificationAnswersItsOwnSender() =
        runTest {
            val scene = scene()
            var page: MailPage? = null
            backgroundScope.launch(Dispatchers.Unconfined) {
                scene.states.requests.pages
                    .collect { page = it }
            }

            MessageOpens(scene.states).open(MessageRequest(AlertedMail("ada", "first"), reply = true))

            val reply = assertIs<ComposeRequest.Reply>(assertIs<MailPage.Compose>(page).request)
            assertEquals("ruby@example.org", reply.original.from.address)
        }

    @Test
    fun moreFromOpensAMailTheListHoldsThereAndAnyOtherOnTheSendersPage() =
        runTest {
            val scene = scene()
            var shown: MailPage? = null
            val navigation = MailNavigation({ shown = it }, mutableStateOf(null)) {}
            val open = scene.row("second")

            scene.states.openSenderMail(open, "first", scene.feed, MailPage.Inbox, navigation)
            assertEquals(
                MailPage.Inbox,
                scene.states.requests.row
                    ?.page,
            )
            assertNull(shown)

            scene.states.openSenderMail(open, "archived", scene.feed, MailPage.Inbox, navigation)
            assertEquals("lee@example.org", assertIs<MailPage.PersonMail>(shown).address)
            assertEquals(
                "archived",
                scene.states.requests.sought
                    ?.mail
                    ?.emailId,
            )
        }

    /** A conversation of two mails in the loaded Inbox: Ruby wrote first, then Lee. */
    private suspend fun TestScope.scene(): TicketScene {
        val scene = TicketScene(backgroundScope)
        scene.server.add(from("ruby", emailAt("first", 11)))
        scene.server.add(from("lee", emailAt("second", 12).replace("t-second", "t-first")))
        scene.states.accounts.reload()
        scene.open()
        scene.await { "second" in scene.ids() && !scene.states.accounts.loading }
        return scene
    }

    private fun from(
        name: String,
        email: String,
    ) = email.replace("\"subject\":", "\"from\": [{\"email\": \"$name@example.org\"}], \"subject\":")
}
