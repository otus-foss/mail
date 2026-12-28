package com.otusfoss.mail.feature.subscriptions.presentation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.avatar.AvatarOptions
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.ResolvedAvatar
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.presentation.avatarRequest
import com.otusfoss.mail.core.newsletters.domain.LeftNewsletters
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey
import com.otusfoss.mail.core.newsletters.domain.Unsubscriptions
import com.otusfoss.mail.core.newsletters.presentation.UnsubscribeFlow
import com.otusfoss.mail.feature.subscriptions.domain.Subscription
import com.otusfoss.mail.feature.subscriptions.domain.SubscriptionLoad
import com.otusfoss.mail.feature.subscriptions.domain.SubscriptionSource
import com.otusfoss.mail.feature.subscriptions.domain.counts
import kotlinx.coroutines.flow.StateFlow

/** How sender avatars load for the rows. */
internal class SubscriptionAvatars(
    val service: AvatarService,
    val options: () -> AvatarOptions,
)

/**
 * The Subscriptions page: the device's newsletters at once, then each account's from its server.
 * It lives as long as the app's pages, so coming back to it shows what it had of the accounts in
 * [accountIds]. [launch] runs work that must finish after the page closes.
 */
@Stable
internal class SubscriptionsState(
    private val source: SubscriptionSource,
    private val unsubscriptions: Unsubscriptions,
    val unsubscribing: UnsubscribeFlow,
    private val avatarLoading: SubscriptionAvatars,
    private val toasts: ToastState,
    private val accountIds: () -> Set<String>,
    private val launch: (suspend () -> Unit) -> Unit,
) {
    /** What the last load found, which may hold rows of an account removed since. */
    private var found by mutableStateOf<List<Subscription>?>(null)

    /** Newest first, of the accounts still connected; null until the device or a server has said what there is. */
    val subscriptions: List<Subscription>? by derivedStateOf {
        val connected = accountIds()
        found?.filter { it.key.accountId in connected }
    }

    var loading by mutableStateOf(false)
        private set

    /** The accounts the last load could not read. */
    private var failedAccounts by mutableStateOf(emptySet<String>())

    val left: StateFlow<LeftNewsletters> get() = unsubscriptions.left

    private val avatars = mutableStateMapOf<SubscriptionKey, ResolvedAvatar>()

    /** The rows whose mail is being read before they are left, so a second tap does nothing. */
    private val reading = mutableSetOf<SubscriptionKey>()

    /** Whether [scope] can lack newsletters because an account in it could not be read. */
    fun failed(scope: MailScopeChoice): Boolean =
        scope.accountId?.let { it in failedAccounts } ?: failedAccounts.isNotEmpty()

    fun avatar(subscription: Subscription): ResolvedAvatar? = avatars[subscription.key]

    /** Loads the avatar of the newest sender, with the initials of the name the row shows. */
    suspend fun loadAvatar(subscription: Subscription) {
        val sender = subscription.newest.message.sender
        val request = sender.copy(name = subscription.name).avatarRequest()
        if (request == null) {
            avatars.remove(subscription.key)
            return
        }
        val options = avatarLoading.options()
        avatarLoading.service.cached(request, options)?.let { avatars[subscription.key] = it }
        avatars[subscription.key] = avatarLoading.service.resolve(request, options)
    }

    suspend fun load() {
        if (loading) return
        loading = true
        failedAccounts = emptySet()
        try {
            read()
        } finally {
            loading = false
        }
    }

    private suspend fun read() {
        unsubscriptions.reload()
        val held = subscriptions?.takeIf { it.isNotEmpty() } ?: source.cached()
        if (held.isNotEmpty()) found = held
        var last = SubscriptionLoad(emptyList())
        try {
            source.load().collect {
                last = it
                // Rows already shown stay until the whole list is in, so they do not move twice.
                if (held.isEmpty()) found = it.found
            }
        } catch (expected: LoginStoreException) {
            last = SubscriptionLoad(emptyList(), failedAccounts = accountIds())
        }
        failedAccounts = last.failedAccounts
        if (failedAccounts.isEmpty() || last.found.isNotEmpty()) found = last.found
        if (failedAccounts.isNotEmpty() && !found.isNullOrEmpty()) {
            toasts.show(ToastMessage("Couldn't refresh subscriptions"))
        }
    }

    /**
     * Leaves [subscription]'s list, as the open mail's newsletter strip does. Its newest mail is
     * read from the server first, since a list row holds only part of its headers, and must still
     * count in [scope].
     */
    fun unsubscribe(
        subscription: Subscription,
        scope: MailScopeChoice,
        openLink: (String) -> Unit,
    ) {
        val held = subscription.leavable ?: return
        if (!reading.add(subscription.key)) return
        launch {
            val mail = source.reread(held)?.takeIf(scope::counts)
            reading -= subscription.key
            val how = mail?.unsubscribe
            if (how == null) {
                toasts.show(ToastMessage("Couldn't unsubscribe. Try again."))
            } else {
                // With one address chosen, the request goes out from that address.
                val chosen = listOfNotNull((scope as? MailScopeChoice.Address)?.address)
                unsubscribing.unsubscribe(mail.message, how.copy(deliveredTo = chosen + how.deliveredTo), openLink)
            }
        }
    }
}
