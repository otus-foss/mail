package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.SUBMISSION_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.stalwartAnswering
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** The toast for a refused draft stays on screen while the draft can change by other ways. */
@OptIn(ExperimentalCoroutinesApi::class)
class KeptDraftToastTest {
    private val services =
        MailServices(
            adaLogins(),
            main = Dispatchers.Unconfined,
            createClient = {
                JmapClient(stalwartAnswering(SUBMISSION_SESSION) { HttpStatusCode.BadRequest to "{}" })
            },
        )
    private val opened = mutableListOf<MailPage>()
    private val screen = CoroutineScope(Job() + Dispatchers.Unconfined)

    @AfterTest
    fun stop() = services.work.cancel()

    @Test
    fun anOldToastOpensTheNewestTextAndNothingOnceTheDraftIsGone() =
        runTest {
            val states =
                MailStates(
                    services,
                    SharedSettings(),
                    screen,
                    MailBehaviorState(),
                    { MailScopeChoice.All },
                    {},
                ) { error("no dates") }
            screen.launch { states.requests.pages.collect { opened += it } }
            await { states.accounts.accounts.firstOrNull() }

            closeWith(states, ComposeRequest.New(), subject = "Lunch")
            val offer = await { toasts().singleOrNull { it.group != null } }
            val id = waiting().single().id

            val fromDrafts = requireNotNull(states.compose.savedRequest(MessageKey(ADA_LOGIN.id, id)))
            closeWith(states, fromDrafts, subject = "Lunch on Friday")
            await { waiting().firstOrNull { it.draft.subject == "Lunch on Friday" } }
            requireNotNull(offer.action).onClick()

            val page = await { opened.singleOrNull() } as MailPage.Compose
            assertEquals("Lunch on Friday", (page.request as ComposeRequest.Resume).draft.subject)

            services.drafts.discard(ADA_LOGIN.id, id)
            requireNotNull(offer.action).onClick()
            await { toasts().firstOrNull { it.text == "Couldn't open draft" } }
            assertEquals(1, opened.size)
        }

    private fun toasts() = services.moveToasts.toasts.messages

    private suspend fun waiting() = services.drafts.list.waiting(ADA_LOGIN.id)

    private fun closeWith(
        states: MailStates,
        request: ComposeRequest,
        subject: String,
    ) {
        val editor = requireNotNull(states.compose.draft(request))
        editor.edit { it.copy(subject = subject) }
        editor.close()
    }

    private suspend fun <T : Any> await(value: suspend () -> T?): T =
        withContext(Dispatchers.Default) {
            withTimeout(10.seconds) { flow { while (true) emit(value().also { delay(10) }) }.filterNotNull().first() }
        }
}
