package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.ThreadObject
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.messages.presentation.actions.ScheduledActions
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Read view's services as the app wires them. */
class ReadWiringTest {
    private val cache = InMemoryMailCache()
    private val server = FakeMailServer("", "").apply { down = true }
    private val sender = MailSender("Grace", "grace@example.org", "ada")
    private val row =
        MailMessage(
            "ada/r2",
            sender,
            "Re: Your invoice",
            "",
            ReceivedAt("2026-10-03", "09:00"),
            MailLocation("Inbox", "Ada", "ada", "ada@example.org", mailboxId = "a", mailboxIds = setOf("a")),
            emailId = "r2",
            conversation =
                MailConversation(
                    threadId = "t1",
                    messageCount = 2,
                    last = ThreadEmail(sender, emptyList(), ReceivedAt("2026-10-03", "09:00")),
                    senders = listOf(sender),
                    answered = false,
                    members = emptyList(),
                ),
        )

    private fun TestScope.read(): ReadContext {
        val scheduler = StandardTestDispatcher(testScheduler)
        val services =
            MailServices(
                logins = adaLogins(),
                createClient = { JmapClient(stalwartLike(STALWART_SESSION, emptyMap(), server::answer, scheduler)) },
                stores = MailDeviceStores(cache = cache),
                io = scheduler,
                main = scheduler,
            )
        val states =
            MailStates(
                services,
                SharedSettings(),
                backgroundScope,
                MailBehaviorState(),
                chosenScope = { MailScopeChoice.All },
                chooseScope = {},
                dates = { error("No date is formatted here") },
            )
        val feed = InboxFeedState(services.mail, backgroundScope)
        return states.reading.context(
            feed,
            person = null,
            own = OwnAddresses(emptyMap()),
            sorted = false,
            scheduled = ScheduledActions({}, {}, {}),
            openSenderMail = { _, _ -> },
            onCompose = {},
        )
    }

    /** The list saved the row's email and, of the older one it archived, only what a row counts. */
    private suspend fun saveThread() {
        cache.write("ada") {
            putObject(CacheKind.Thread, "t1", ThreadObject.serializer(), ThreadObject("t1", listOf("r1", "r2")))
            putObject(CacheKind.Email, "r2", EmailObject.serializer(), email("r2", "a", "2026-10-03"))
            putObject(CacheKind.Member, "r1", EmailObject.serializer(), email("r1", "v", "2026-10-01"))
        }
    }

    private fun email(
        id: String,
        mailbox: String,
        day: String,
    ) = EmailObject(id, threadId = "t1", mailboxIds = mapOf(mailbox to true), receivedAt = "${day}T09:00:00Z")

    @Test
    fun offlineTheLoaderSaysItsPagesAreNotAll() =
        runTest {
            saveThread()

            val found = read().loads.pages.load(row)

            assertEquals(false, found?.complete)
            assertEquals(listOf("r2"), found?.pages?.map { it.emailId })
        }
}
