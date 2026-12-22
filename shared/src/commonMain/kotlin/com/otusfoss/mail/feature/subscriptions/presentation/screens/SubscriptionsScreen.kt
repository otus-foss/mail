package com.otusfoss.mail.feature.subscriptions.presentation.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.feedback.components.PullToRefresh
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.shared.pages.components.pageSideInset
import com.otusfoss.core.designsystem.shared.panels.components.ChipPlacement
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanel
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.shared.panels.elements.PanelTitle
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.newsletters.presentation.components.UnsubscribeWebPrompt
import com.otusfoss.mail.feature.subscriptions.domain.Subscription
import com.otusfoss.mail.feature.subscriptions.presentation.SubscriptionsState
import com.otusfoss.mail.feature.subscriptions.presentation.components.SubscriptionDates
import com.otusfoss.mail.feature.subscriptions.presentation.components.SubscriptionList
import com.otusfoss.mail.feature.subscriptions.presentation.components.SubscriptionRowActions
import com.otusfoss.mail.feature.subscriptions.presentation.components.SubscriptionsPlaceholder
import kotlinx.coroutines.launch

/** Where the page leads: the sidebar, a newsletter's mail, and a web page outside the app. */
internal class SubscriptionsNavigation(
    val onOpenNavigation: () -> Unit,
    val onOpen: (Subscription) -> Unit,
    val openLink: (String) -> Unit,
)

/**
 * The newsletters in the mail [mailScope] shows, one row each, with a way to leave each. It loads
 * when it opens and on a pull.
 */
@Composable
internal fun SubscriptionsScreen(
    state: SubscriptionsState,
    mailScope: MailScopeChoice,
    dates: SubscriptionDates,
    navigation: SubscriptionsNavigation,
) {
    LaunchedEffect(state) { state.load() }
    val scope = rememberCoroutineScope()
    val reload: () -> Unit = { scope.launch { state.load() } }
    val left by state.left.collectAsState()
    val rows = state.subscriptions?.filter { mailScope.shows(it.newest.message) }
    ProvideTextStyle(panelTextStyle()) {
        Column(Modifier.fillMaxSize().belowControlPanel()) {
            ContextPanel(
                placement = ChipPlacement.None,
                navigation = { PanelNavigation("Open navigation", navigation.onOpenNavigation) },
            ) {
                PanelTitle("Subscriptions", Modifier.padding(start = PanelTokens.titleStart))
            }
            PullToRefresh(state.loading && !rows.isNullOrEmpty(), reload, Modifier.weight(1f)) {
                if (rows.isNullOrEmpty()) {
                    val loading = state.loading || (state.subscriptions == null && !state.failed)
                    SubscriptionsPlaceholder(loading, state.failed, reload)
                } else {
                    SubscriptionList(
                        rows,
                        state,
                        left,
                        dates,
                        SubscriptionRowActions(navigation.onOpen) { state.unsubscribe(it, navigation.openLink) },
                        Modifier.fillMaxSize().pageSideInset(),
                    )
                }
            }
        }
    }
    UnsubscribeWebPrompt(state.unsubscribing, navigation.openLink)
}
