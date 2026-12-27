package com.otusfoss.mail.app

import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.testing.emailAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class MessageOpensTest {
    @BeforeTest
    fun setMain() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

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
