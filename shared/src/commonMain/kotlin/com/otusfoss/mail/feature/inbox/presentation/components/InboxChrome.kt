package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.shared.filters.components.FilterShowBar
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.ActionBarPlace
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.actions.ActionSubject
import com.otusfoss.mail.core.messages.presentation.actions.ListSubject
import com.otusfoss.mail.core.messages.presentation.actions.barFor
import com.otusfoss.mail.core.messages.presentation.actions.offer
import com.otusfoss.mail.core.messages.presentation.components.MailActionBar
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.searchMessages
import com.otusfoss.mail.feature.inbox.presentation.FilterCount
import com.otusfoss.mail.feature.inbox.presentation.InboxFilterState
import com.otusfoss.mail.feature.inbox.presentation.InboxState
import com.otusfoss.mail.feature.inbox.presentation.showLabel

/**
 * The bar under the list: the selection's while rows are selected, none while searching, and the
 * list's otherwise. Without [actions] there is no bar, and Scheduled has none: its mail is
 * edited or sent from its Read view. While the [header] panel shows every
 * filter, its Show button takes the bar's place, and while it shows a typed search, the search's.
 */
internal fun inboxBar(
    listed: ListedMail,
    state: InboxState,
    rows: InboxRows,
    actions: MessageActions?,
    onCompose: (ComposeRequest) -> Unit,
    header: InboxHeaderActions,
): (@Composable () -> Unit)? =
    when {
        header.showsFilters -> {
            { InboxFilterBar(header.overlays.filters, header::showFiltered) }
        }

        header.showsSearchBar(state) -> {
            { SearchResultsBar(listed, state) { header.expansion.let { !it.moving && it.position >= 1f } } }
        }

        actions == null ||
            state.searching ||
            actions.cleanup?.listRole?.invoke() == MailboxRole.Scheduled -> {
            null
        }

        rows.selected.isNotEmpty() -> {
            { SelectionBar(rows.selected, actions, rows.clearSelection) }
        }

        else -> {
            { InboxBar(listed.messages, state, listed.filters, actions, header::openFilters, onCompose) }
        }
    }

/** [state]'s Show and Reset in an action bar of their own; Show runs [onApply]. */
@Composable
private fun InboxFilterBar(
    state: InboxFilterState,
    onApply: () -> Unit,
) {
    // The last count stays while the next one is counted, so the label rolls from one to the other.
    var count by remember { mutableStateOf(state.count) }
    state.count.takeIf { it != FilterCount.Counting }?.let { count = it }
    FilterShowBar(
        count.showLabel,
        onApply,
        state::reset,
        applyEnabled = count != FilterCount.Known(0),
        resetEnabled = state.draft?.isDefault == false,
    )
}

/**
 * The message list's bar while nothing is selected. Search opens the search field, Filters runs
 * [onFilters], and Mark all read marks the messages [state] shows. Actions that need a message
 * stay disabled.
 */
@Composable
private fun InboxBar(
    messages: List<MailMessage>,
    state: InboxState,
    filters: InboxFilters,
    actions: MessageActions,
    onFilters: () -> Unit,
    onCompose: (ComposeRequest) -> Unit,
) {
    val matching = state.matching
    val results = remember(messages, matching, filters) { searchMessages(messages, matching, filters) }
    val list = ListSubject(results, matching.accounts.singleOrNull(), state::startSearch, onFilters, onCompose)
    val subject = ActionSubject(actions, list = list)
    MailActionBar(
        actions.saved().barFor(ActionBarPlace.Inbox, actions.cleanup?.listRole?.invoke(), subject::offer),
        onAction = { it.run() },
    )
}

/** Row taps, long presses, and drags: opening marks a message read as the saved behavior asks. */
internal fun rowGestures(
    actions: MessageActions?,
    selected: List<MailMessage>,
    onToggle: (MailMessage) -> Unit,
    onSelect: (Set<String>) -> Unit,
    onOpen: (MailMessage) -> Unit,
): RowGestures =
    RowGestures(actions, selected.map { it.id }.toSet(), onToggle, onSelect) { message ->
        actions?.opened(message)
        onOpen(message)
    }

/** Without [item] when it is in, else with it added at the end. */
internal fun <T> List<T>.toggled(item: T): List<T> = if (item in this) this - item else this + item

/** Without [item] when it is in, else with it added. */
internal fun <T> Set<T>.toggled(item: T): Set<T> = if (item in this) this - item else this + item
