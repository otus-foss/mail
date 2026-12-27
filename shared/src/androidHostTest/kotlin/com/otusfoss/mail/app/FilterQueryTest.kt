package com.otusfoss.mail.app

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.domain.RecipientField
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.ListBase
import com.otusfoss.mail.testing.SUBMISSION_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.answerEach
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

/** The query a page's filters give its list, composed without a screen. */
@RunWith(RobolectricTestRunner::class)
class FilterQueryTest {
    private val identities = CompletableDeferred<Unit>()
    private val services =
        MailServices(adaLogins(), main = Dispatchers.Unconfined) {
            JmapClient(
                stalwartLike(SUBMISSION_SESSION) { body ->
                    if ("Identity/get" !in body) awaitCancellation()
                    identities.await()
                    answerEach(body) { _, _, _ -> """{"list": [{"id": "i1", "email": "$ALIAS"}]}""" }
                },
            )
        }
    private val screen = CoroutineScope(Job() + Dispatchers.Unconfined)
    private val frames = BroadcastFrameClock()
    private val recomposer = Recomposer(Dispatchers.Unconfined + frames)

    @AfterTest
    fun close() {
        recomposer.cancel()
        screen.cancel()
        services.work.cancel()
    }

    @Test
    fun aSendingAddressThatLoadsLaterJoinsTheListsQuery() =
        runBlocking {
            val states =
                MailStates(services, SharedSettings(), screen, MailBehaviorState(), { MailScopeChoice.All }, {}) {
                    error("no dates")
                }
            val feed = InboxFeedState(services.mail, screen)
            states.list.pageFilters.keep(MailPage.Inbox, InboxFilters(receivedIn = setOf(RecipientField.Cc)))
            screen.launch(frames) { recomposer.runRecomposeAndApplyChanges() }
            Composition(NoNodes(), recomposer).setContent {
                rememberPageFilters(states, MailPage.Inbox, ListBase.folder("Inbox", emptyList()), feed)
            }

            identities.complete(Unit)

            withTimeout(10.seconds) {
                while (ALIAS !in feed.query.ownAddresses) {
                    Snapshot.sendApplyNotifications()
                    frames.sendFrame(0)
                    delay(10)
                }
            }
        }

    /** Takes a composition that draws nothing. */
    private class NoNodes : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(
            index: Int,
            instance: Unit,
        ) = Unit

        override fun insertBottomUp(
            index: Int,
            instance: Unit,
        ) = Unit

        override fun remove(
            index: Int,
            count: Int,
        ) = Unit

        override fun move(
            from: Int,
            to: Int,
            count: Int,
        ) = Unit

        override fun onClear() = Unit
    }

    private companion object {
        const val ALIAS = "work@example.org"
    }
}
