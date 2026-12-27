package com.otusfoss.mail.feature.subscriptions.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.avatar.AvatarOptions
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.newsletters.domain.UnsubscribeResult
import com.otusfoss.mail.core.newsletters.domain.Unsubscriber
import com.otusfoss.mail.core.newsletters.domain.Unsubscriptions
import com.otusfoss.mail.core.newsletters.presentation.UnsubscribeFlow
import com.otusfoss.mail.feature.subscriptions.domain.NewsletterMail
import com.otusfoss.mail.feature.subscriptions.domain.Subscription
import com.otusfoss.mail.feature.subscriptions.domain.SubscriptionLoad
import com.otusfoss.mail.feature.subscriptions.domain.SubscriptionSource
import com.otusfoss.mail.feature.subscriptions.domain.subscriptions
import com.otusfoss.mail.testing.ADA_INBOX
import com.otusfoss.mail.testing.mailMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class SubscriptionsStateTest {
    private val ada =
        NewsletterMail(
            mailMessage("m1", location = ADA_INBOX.copy(accountId = "ada")),
            Instant.parse("2026-12-01T08:00:00Z"),
            listId = "gazette.example.org",
        )

    @Test
    fun anAccountThatCannotBeReadFailsItsOwnViewWhileAnotherHasRows() =
        runTest {
            val state = state(SubscriptionLoad(listOf(ada).subscriptions(), failedAccounts = setOf("bob")))
            state.load()
            assertEquals(1, state.subscriptions?.size)
            assertEquals(true, state.failed(MailScopeChoice.Account("bob")))
            assertEquals(true, state.failed(MailScopeChoice.Address("bob", "bob@example.org")))
            assertEquals(false, state.failed(MailScopeChoice.Account("ada")))
        }

    @Test
    fun aRemovedAccountsRowsGoAtOnceAndStayAwayWhileTheOtherAccountIsOffline() =
        runTest {
            val state =
                state(
                    SubscriptionLoad(listOf(ada).subscriptions()),
                    SubscriptionLoad(emptyList(), failedAccounts = setOf("bob")),
                )
            state.load()
            assertEquals(listOf("ada"), state.subscriptions?.map { it.key.accountId })

            accountIds = setOf("bob")
            assertEquals(emptyList(), state.subscriptions)

            state.load()
            assertEquals(emptyList(), state.subscriptions)
            assertEquals(true, state.failed(MailScopeChoice.All))
        }

    @Test
    fun aLoadThatEndsAfterItsAccountWasRemovedShowsNoneOfItsRows() =
        runTest {
            val state = state(SubscriptionLoad(listOf(ada).subscriptions()))
            accountIds = setOf("bob")
            state.load()
            assertEquals(emptyList(), state.subscriptions)
        }

    @Test
    fun loginsThatCannotBeReadKeepTheRowsShown() =
        runTest {
            val state = state(SubscriptionLoad(listOf(ada).subscriptions()), null)
            state.load()
            state.load()
            assertEquals(1, state.subscriptions?.size)
            assertEquals(true, state.failed(MailScopeChoice.All))
        }

    private var accountIds by mutableStateOf(setOf("ada", "bob"))

    /** The page's state over a source whose loads give [loads] in turn, failing for a null one. */
    private fun state(vararg loads: SubscriptionLoad?): SubscriptionsState {
        val left = loads.toMutableList()
        val toasts = ToastState()
        val unsubscriptions = Unsubscriptions()
        return SubscriptionsState(
            object : SubscriptionSource {
                override suspend fun cached() = emptyList<Subscription>()

                override fun load(): Flow<SubscriptionLoad> {
                    val next = left.removeAt(0)
                    return flow { emit(next ?: throw LoginStoreException("unreadable")) }
                }

                override suspend fun reread(mail: NewsletterMail) = null
            },
            unsubscriptions,
            UnsubscribeFlow(Unsubscriber { _, _ -> UnsubscribeResult.Done }, unsubscriptions, toasts) {},
            SubscriptionAvatars(AvatarService()) { AvatarOptions() },
            toasts,
            { accountIds },
        ) {}
    }
}
