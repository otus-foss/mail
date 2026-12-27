package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.filters.components.FilterShowBar
import com.otusfoss.core.designsystem.shared.pages.components.ignoreSecondTap
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.ActionBarPlace
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.actions.ActionSubject
import com.otusfoss.mail.core.messages.presentation.actions.ListExtras
import com.otusfoss.mail.core.messages.presentation.actions.ListFilters
import com.otusfoss.mail.core.messages.presentation.actions.ListSubject
import com.otusfoss.mail.core.messages.presentation.actions.barFor
import com.otusfoss.mail.core.messages.presentation.actions.offer
import com.otusfoss.mail.core.messages.presentation.components.MailActionBar
import com.otusfoss.mail.feature.inbox.domain.has
import com.otusfoss.mail.feature.inbox.domain.with
import com.otusfoss.mail.feature.inbox.presentation.FilterCount
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import com.otusfoss.mail.feature.inbox.presentation.InboxFilterState
import com.otusfoss.mail.feature.inbox.presentation.InboxState
import com.otusfoss.mail.feature.inbox.presentation.showLabel
import com.otusfoss.mail.feature.inbox.presentation.viewToSave

/**
 * The bar under the list: the selection's while rows are selected, also among search results, and
 * otherwise the list's, or none while searching. Without [actions] there is no bar, and Scheduled
 * has none: its mail is edited or sent from its Read view. While the [header] panel shows every
 * filter, its Show button takes the bar's place, and while it shows a typed search, the search's.
 * The list's bar takes no taps for a moment when it comes back after the selection's or the filters',
 * so a double tap on Mark read or Show does not go on to press Mark all read or New mail.
 */
internal fun inboxBar(
    loaded: LoadedMail,
    state: InboxState,
    rows: InboxRows,
    actions: MessageActions?,
    page: InboxContext,
    header: InboxHeaderActions,
    dateFormatter: DateFormatter,
): (@Composable () -> Unit)? {
    val shown: (@Composable () -> Unit)? =
        when {
            header.showsFilters -> {
                {
                    val filters = header.overlays.filters
                    val view = filters.draft?.let { page.viewToSave(it, filters.home, state, dateFormatter) }
                    InboxFilterBar(filters, header::showFiltered, page.views?.barActions(view, header).orEmpty())
                }
            }

            header.showsSearchBar(state) -> {
                {
                    SearchResultsBar(
                        loaded.listed,
                        state,
                        loaded.status,
                    ) { header.expansion.let { !it.moving && it.position >= 1f } }
                }
            }

            actions == null || actions.cleanup?.listRole?.invoke() == MailboxRole.Scheduled -> {
                null
            }

            rows.selected.isNotEmpty() -> {
                { SelectionBar(rows.selected, actions, rows.clearSelection) }
            }

            state.searching -> {
                null
            }

            else -> {
                InboxBarActions(
                    header::openFilters,
                    header.overlays.filters::update,
                    rows.selectAll,
                    page.onCompose,
                    page.folderPage,
                ).let { bar -> { InboxBar(loaded.listed, state, actions, bar) } }
            }
        }
    return shown?.let { bar -> { SettlingBar(header.showsFilters || rows.selected.isNotEmpty(), bar) } }
}

/**
 * [bar], which takes no taps for a moment when it is the list's coming back after one that [covered]
 * it, the selection's or the filters'. Every bar goes through here, so that it sees this happen.
 */
@Composable
private fun SettlingBar(
    covered: Boolean,
    bar: @Composable () -> Unit,
) {
    val settling = Modifier.ignoreSecondTap(covered)
    Box(if (covered) Modifier else settling) { bar() }
}

/** [state]'s Show, Reset, and [more] actions in an action bar of their own; Show runs [onApply]. */
@Composable
private fun InboxFilterBar(
    state: InboxFilterState,
    onApply: () -> Unit,
    more: List<UiAction>,
) {
    // The last count stays while the next one is counted, so the label rolls from one to the other.
    var count by remember { mutableStateOf(state.count) }
    state.count.takeIf { it != FilterCount.Counting }?.let { count = it }
    FilterShowBar(
        count.showLabel,
        onApply,
        state::reset,
        applyEnabled = count != FilterCount.Known(0),
        resetEnabled = state.draft != state.home,
        more = more,
    )
}

/**
 * The message list's bar while nothing is selected. Search opens the search field, Mark all read
 * marks the messages [state] shows of [listed], Select all selects them, a Filter button turns its
 * filter on or off, and a Go to button opens its folder. Actions that need a message stay
 * disabled.
 */
@Composable
private fun InboxBar(
    listed: ListedMail,
    state: InboxState,
    actions: MessageActions,
    page: InboxBarActions,
) {
    val matching = state.matching
    val filters = listed.filters
    val results = listed.matching(matching)
    val extras =
        ListExtras(
            ListFilters(filters::has) { filter, on -> page.onFilter(filters.with(filter, on)) },
            onSelectAll = { page.onSelectAll(results) },
            folderPage = page.folderPage,
        )
    val account = matching.accounts.singleOrNull()
    val list = ListSubject(results, account, state::startSearch, page.onFilters, page.onCompose, extras)
    val subject = ActionSubject(actions, list = list)
    MailActionBar(
        actions.saved().barFor(ActionBarPlace.Inbox, actions.cleanup?.listRole?.invoke(), subject::offer),
        onAction = { it.run() },
    )
}

/**
 * Row taps, holds, drags, and swipes: opening marks a message read as the saved behavior
 * asks. A Move swipe picks its folder in [sheets], where a date pill opens too.
 */
internal fun rowGestures(
    actions: MessageActions?,
    selected: List<MailMessage>,
    sheets: RowSheets,
    onToggle: (MailMessage) -> Unit,
    onSelect: (Set<String>) -> Unit,
    preview: PreviewHold,
    onOpen: (MailMessage) -> Unit,
): RowGestures =
    RowGestures(actions, selected, sheets.move::choose, onToggle, onSelect, preview, sheets.date::open) { message ->
        actions?.opened(message)
        onOpen(message)
    }

/** Without [item] when it is in, else with it added at the end. */
internal fun <T> List<T>.toggled(item: T): List<T> = if (item in this) this - item else this + item

/** Without [item] when it is in, else with it added. */
internal fun <T> Set<T>.toggled(item: T): Set<T> = if (item in this) this - item else this + item
