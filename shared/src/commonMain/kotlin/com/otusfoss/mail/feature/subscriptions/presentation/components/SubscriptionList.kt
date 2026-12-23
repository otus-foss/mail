package com.otusfoss.mail.feature.subscriptions.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.subscriptions.components.SubscriptionEntry
import com.otusfoss.core.designsystem.mail.subscriptions.components.SubscriptionStatus
import com.otusfoss.core.designsystem.mail.subscriptions.components.SubscriptionText
import com.otusfoss.core.designsystem.shared.people.components.ChipAvatar
import com.otusfoss.core.designsystem.shared.rows.components.EntryNeighbors
import com.otusfoss.core.designsystem.shared.rows.components.entryNeighbors
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import com.otusfoss.mail.core.messages.presentation.components.StayAtTop
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.core.messages.presentation.components.mailToday
import com.otusfoss.mail.core.messages.presentation.listDateLabel
import com.otusfoss.mail.core.newsletters.domain.LeftNewsletters
import com.otusfoss.mail.core.settings.domain.MailListLayout
import com.otusfoss.mail.feature.subscriptions.domain.Subscription
import com.otusfoss.mail.feature.subscriptions.presentation.SubscriptionsState

/**
 * How rows look, as in the mail lists: how they date their mail, and the avatar of the account each
 * belongs to, by account id.
 */
internal data class SubscriptionLook(
    val dates: DateFormatter,
    val layout: MailListLayout,
    val accountAvatars: Map<String, ChipAvatar>,
)

/** What a tap on a row, and on its button, does. */
internal class SubscriptionRowActions(
    val onOpen: (Subscription) -> Unit,
    val onUnsubscribe: (Subscription) -> Unit,
)

/**
 * One row per newsletter, the one that sent last first. When they come to several accounts, a badge
 * on each row shows which.
 */
@Composable
internal fun SubscriptionList(
    subscriptions: List<Subscription>,
    state: SubscriptionsState,
    left: LeftNewsletters,
    look: SubscriptionLook,
    actions: SubscriptionRowActions,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val mixed = remember(subscriptions) { subscriptions.distinctBy { it.key.accountId }.size > 1 }
    val rowLook = if (mixed) look else look.copy(accountAvatars = emptyMap())
    StayAtTop(listState, subscriptions.firstOrNull()?.listKey)
    LazyColumn(
        modifier,
        listState,
        contentPadding = PaddingValues(vertical = PageTokens.contentInset),
        verticalArrangement = Arrangement.spacedBy(EntryTokens.gap),
    ) {
        itemsIndexed(subscriptions, key = { _, row -> row.listKey }) { index, row ->
            SubscriptionRow(
                row,
                state,
                row.status(left),
                rowLook,
                actions,
                entryNeighbors(index, subscriptions.size),
                Modifier.animateItem(motionTween(), motionTween(), motionTween()),
            )
        }
    }
}

@Composable
private fun SubscriptionRow(
    subscription: Subscription,
    state: SubscriptionsState,
    status: SubscriptionStatus,
    look: SubscriptionLook,
    actions: SubscriptionRowActions,
    neighbors: EntryNeighbors,
    modifier: Modifier,
) {
    LaunchedEffect(subscription.key, subscription.newest.message.sender) { state.loadAvatar(subscription) }
    val message = subscription.newest.message
    val date = look.dates.listDateLabel(message.received, mailToday(), look.layout)
    val account = look.accountAvatars[subscription.key.accountId]
    val description = listOfNotNull("Last email $date", account?.let { "${message.location.account} account" })
    SubscriptionEntry(
        SubscriptionText(subscription.name, date, description.joinToString()),
        chipAvatar(state.avatar(subscription), subscription.name, message.sender.address),
        status,
        onOpen = { actions.onOpen(subscription) },
        onUnsubscribe = { actions.onUnsubscribe(subscription) },
        modifier = modifier,
        neighbors = neighbors,
        badge = account,
    )
}

private val Subscription.listKey: String
    get() = "${key.accountId}/${key.newsletter}"

private fun Subscription.status(left: LeftNewsletters): SubscriptionStatus =
    when {
        left.covers(key, newest.received) -> SubscriptionStatus.Unsubscribed
        leavable == null -> SubscriptionStatus.NoWayOut
        else -> SubscriptionStatus.Subscribed
    }
