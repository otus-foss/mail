package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.SenderKey
import com.otusfoss.mail.core.newsletters.presentation.UnsubscribeFlow
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.core.text.presentation.openLink
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.presentation.ListBase
import com.otusfoss.mail.feature.subscriptions.data.JmapSubscriptions
import com.otusfoss.mail.feature.subscriptions.presentation.SubscriptionAvatars
import com.otusfoss.mail.feature.subscriptions.presentation.SubscriptionsNavigation
import com.otusfoss.mail.feature.subscriptions.presentation.SubscriptionsState
import com.otusfoss.mail.feature.subscriptions.presentation.components.SubscriptionLook
import com.otusfoss.mail.feature.subscriptions.presentation.screens.SubscriptionsScreen
import kotlinx.coroutines.launch

/** The Subscriptions page's state, whose requests run in the process's scope. */
internal fun subscriptionsState(
    services: MailServices,
    behavior: MailBehaviorState,
): SubscriptionsState {
    val launch: (suspend () -> Unit) -> Unit = { task -> services.work.launch { task() } }
    val toasts = services.moveToasts.toasts
    val unsubscriptions = services.stores.unsubscriptions
    return SubscriptionsState(
        JmapSubscriptions(
            services.connections,
            services.cache,
            services.mailboxes,
            services.serverSites,
            services.domains,
        ),
        unsubscriptions,
        UnsubscribeFlow(services.newsletters, unsubscriptions, toasts, launch = launch),
        SubscriptionAvatars(services.avatars, behavior::avatarOptions),
        toasts,
        launch,
    )
}

/** The Subscriptions page, and one newsletter's mail. */
@Composable
internal fun SubscriptionPages(
    page: MailPage,
    states: MailStates,
    navigation: MailNavigation,
) {
    if (page is MailPage.SubscriptionMail) {
        SubscriptionMailPage(page, states, navigation)
    } else {
        SubscriptionsPage(states, navigation)
    }
}

@Composable
private fun SubscriptionsPage(
    states: MailStates,
    navigation: MailNavigation,
) {
    val uriHandler = LocalUriHandler.current
    val accounts = states.accounts.accounts
    val avatars = remember(states.ownAvatars) { MailAccountAvatars(states.ownAvatars) }
    LaunchedEffect(accounts) { avatars.load(accounts) }
    SubscriptionsScreen(
        states.subscriptions,
        states.mailScope,
        SubscriptionLook(
            LocalDateFormatter.current,
            states.behavior.behavior.list.layout,
            accounts.associate { it.id to avatars.accountAvatar(it) },
        ),
        SubscriptionsNavigation(
            navigation.openSidebar,
            onOpen = {
                // A sender's list needs an address to filter by, and its filter pill crashes without one.
                if (it.addresses.isNotEmpty()) {
                    navigation.go(MailPage.SubscriptionMail(it.key.accountId, it.name, it.addresses))
                }
            },
            openLink = { openLink(uriHandler::openUri, it) },
        ),
    )
}

/** One newsletter's mail: the list filtered to its sender. */
@Composable
private fun SubscriptionMailPage(
    page: MailPage.SubscriptionMail,
    states: MailStates,
    navigation: MailNavigation,
) {
    // Before the list, so its search and selection take back first.
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = { navigation.back(page) },
    )
    // With one account there is nothing to tell apart, so no account filter shows.
    val account = page.accountId.takeIf { states.accounts.accounts.size > 1 }
    val filters = InboxFilters(from = setOf(SenderKey(page.name, page.addresses.toSet())), account = account)
    FeedPage(
        page,
        MailScope.AllMail,
        ListBase.folder(page.name, states.behavior.behavior.list.pills, startingFilters = filters),
        states,
        navigation,
    )
}
