package com.otusfoss.mail.feature.subscriptions.presentation

import com.otusfoss.mail.feature.subscriptions.domain.Subscription

/** Where the page leads: the sidebar, a newsletter's mail, and a web page outside the app. */
internal class SubscriptionsNavigation(
    val onOpenNavigation: () -> Unit,
    val onOpen: (Subscription) -> Unit,
    val openLink: (String) -> Unit,
)
