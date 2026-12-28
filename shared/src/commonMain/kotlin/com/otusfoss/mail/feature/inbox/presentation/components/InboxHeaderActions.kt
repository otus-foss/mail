package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.panels.components.PanelExpansion
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.countScope
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import com.otusfoss.mail.feature.inbox.presentation.InboxFilterState
import com.otusfoss.mail.feature.inbox.presentation.InboxState
import com.otusfoss.mail.feature.inbox.presentation.QuickViewContext

/**
 * Closes [state]'s search and the keyboard, also on system back while searching, and turns off the
 * page filters the search's [changes] turned on.
 */
@Composable
private fun searchCloser(
    state: InboxState,
    filters: InboxFilterState,
    changes: SearchFilterChanges,
): () -> Unit {
    val focus = LocalFocusManager.current
    val closeSearch = {
        state.closeSearch()
        changes.undo(filters)
        focus.clearFocus()
    }
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.searching,
        onBackCompleted = closeSearch,
    )
    return closeSearch
}

/** What the control panel's buttons do besides editing the search. */
internal class InboxHeaderActions(
    val closeSearch: () -> Unit,
    val onOpenNavigation: () -> Unit,
    val overlays: InboxOverlays,
    val expansion: PanelExpansion,
    val grown: @Composable () -> Unit,
    private val searchChanges: SearchFilterChanges,
    private val people: () -> FilterPeople,
) {
    /**
     * Whether a keyboard may open the quick view: [quick] holds something, and no search, selection,
     * or account switcher has the panel.
     */
    fun keysOpenQuickView(
        state: InboxState,
        quick: QuickViewContext,
        selecting: Boolean,
    ): Boolean =
        !state.searching && !selecting && !overlays.accountsOpen &&
            (quick.modules.isNotEmpty() || quick.targets.isNotEmpty())

    /** Whether an overlay or the grown panel covers the list. */
    fun covers(state: InboxState): Boolean = overlays.cover(state) || expansion.expanded

    /** Whether a typed search fills the grown room, so the bar can show its results. */
    fun showsSearchBar(state: InboxState): Boolean = state.searchSurfaceOpen && state.search.query.isNotBlank()

    /** Whether the panel has grown to every filter, whose own Show button stands in for the action bar. */
    val showsFilters: Boolean get() = overlays.filters.isOpen

    /** Grows the panel to every filter. */
    fun openFilters() {
        expansion.expandTo(Int.MAX_VALUE)
    }

    /** Drops the panel's draft and brings the panel back to its usual height. */
    fun closeFilters() {
        expansion.collapse()
        overlays.filters.close()
    }

    /**
     * Shows the mail the panel's filters pick and brings the panel back to its usual height, unless
     * a name typed in From or To still fits nobody or several people.
     */
    fun showFiltered() {
        if (!overlays.filters.pickTyped(people())) return
        // The filters Show applies are the user's now, also those a search turned on.
        searchChanges.keep()
        expansion.collapse()
        overlays.filters.show()
    }
}

/**
 * The control panel's actions on [page], and the room it grows into: the quick view's modules
 * read [filters] and the [loaded] mail and open a file's mail by [rows].
 */
@Composable
internal fun rememberHeaderActions(
    state: InboxState,
    page: InboxContext,
    filters: InboxFilterState,
    loaded: LoadedMail,
    rows: InboxRows,
    onOpenNavigation: () -> Unit,
    dateFormatter: DateFormatter,
): InboxHeaderActions {
    val focus = LocalFocusManager.current
    val changes = rememberSaveable(saver = SearchFilterChanges.saver) { SearchFilterChanges() }
    SyncSearchFolders(state.searching, page.searchFolders, state.search, filters, changes)
    val closeSearch = searchCloser(state, filters, changes)
    val roomHeight = if (state.searchSurfaceOpen) searchRoomHeight(state.search.query.isNotBlank()) else null
    val typed = state.search.query.isNotBlank()
    val expansion =
        rememberInboxExpansion(page.quick, filters, roomHeight, typed) {
            leaveSearch(state, filters, closeSearch)
        }
    // Results showing take the cursor from the field, so a tap on it is a fresh focus again.
    LaunchedEffect(state.resultsShown) { if (state.resultsShown) focus.clearFocus() }
    val overlays = rememberInboxOverlays(filters)
    val sources = QuickSources(filters, page, loaded.messages, rows.gestures.onOpen) { expansion.collapse() }
    val room =
        SearchRoom(state, sources, rows.gestures, dateFormatter, changes, loaded) {
            focus.clearFocus()
            expansion.expandTo(Int.MAX_VALUE)
        }
    return InboxHeaderActions(
        closeSearch,
        onOpenNavigation,
        overlays,
        expansion,
        grownPanel(expansion, sources, room, dateFormatter),
        changes,
        people = { filters.people(page.filterOptions, loaded.messages) },
    )
}

/**
 * Gives [filters] the folders a search starts from, [searchFolders], and the scope it counts in
 * while [searching], and notes the page's filters as a search starts so closing it sets its folder
 * choices back.
 */
@Composable
private fun SyncSearchFolders(
    searching: Boolean,
    searchFolders: Set<FolderRef>,
    search: InboxSearch,
    filters: InboxFilterState,
    changes: SearchFilterChanges,
) {
    val defaultFolders = if (searching) searchFolders else emptySet()
    val countScope = if (searching) search.countScope() else null
    SideEffect { filters.useSearchDefaults(defaultFolders, countScope) }
    LaunchedEffect(searching) {
        if (searching) changes.startSearch(filters.applied) else changes.undo(filters)
    }
}

/** Shows the search's results once the room closes, or ends a search with nothing typed or picked. */
private fun leaveSearch(
    state: InboxState,
    filters: InboxFilterState,
    closeSearch: () -> Unit,
) {
    // Where the terms match narrows nothing until there are terms.
    val picked =
        state.search.copy(field = state.defaultSearch.field) != state.defaultSearch ||
            filters.applied.hasFolderOverride
    if (state.search.query.isBlank() && !picked) closeSearch() else state.showResults()
}

/** What the panel grows: the quick view or search [room], then every filter. */
private fun grownPanel(
    expansion: PanelExpansion,
    sources: QuickSources,
    room: SearchRoom,
    dateFormatter: DateFormatter,
): @Composable () -> Unit = { ExpandedInboxContent(ExpandedInbox(expansion, sources, room, dateFormatter)) }
