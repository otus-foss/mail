package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_filter_list
import com.otusfoss.core.designsystem.shared.controls.elements.IconButton
import com.otusfoss.core.designsystem.shared.controls.elements.IconButtonLook
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.panels.components.AccountStack
import com.otusfoss.core.designsystem.shared.panels.components.ChipPlacement
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanel
import com.otusfoss.core.designsystem.shared.panels.components.GROWN_EXPANDED_STOP
import com.otusfoss.core.designsystem.shared.panels.components.PanelExpansion
import com.otusfoss.core.designsystem.shared.panels.components.PanelMotion
import com.otusfoss.core.designsystem.shared.panels.components.PanelSearchPill
import com.otusfoss.core.designsystem.shared.panels.components.PillSearch
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigationIcon
import com.otusfoss.core.designsystem.shared.panels.elements.PanelTextAction
import com.otusfoss.core.designsystem.shared.panels.elements.PanelTitle
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.mail.core.messages.presentation.components.MailScopeSwitch
import com.otusfoss.mail.core.messages.presentation.icon
import com.otusfoss.mail.core.settings.presentation.icon
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.presentation.CategoryTabs
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import com.otusfoss.mail.feature.inbox.presentation.badgeCount

/**
 * The inbox's control panel: the chevron, the "Search Inbox" pill, and the account stack, with the
 * pills across its edge. It collapses with the list by [PanelLook.collapse]. While rows are
 * selected it shows the selection instead, and while [searching] the search field and its filters.
 */
@Composable
fun InboxPanel(
    searching: Boolean,
    search: InboxSearch,
    dateFormatter: DateFormatter,
    context: InboxContext,
    actions: InboxPanelActions,
    selection: FilterSelection,
    look: PanelLook,
) {
    // While the panel grows a search room it keeps its pills; the search's own chips come with the results.
    val searchChips = searching && look.expansion == null
    val railShown = searchChips || context.pills.shown.isNotEmpty()
    val selecting = look.selecting
    if (selecting != null) {
        SelectionPanel(selecting, railShown, look.collapse)
        return
    }
    val scope = context.scope
    // While searching, the room the panel grows is the search's.
    val quickView = Modifier.opensQuickView(look.expansion.takeUnless { searching })
    ContextPanel(
        // Without pills, the filter button moves into the header and the list gets the row's space.
        placement = if (railShown) ChipPlacement.Overlapping else ChipPlacement.None,
        navigation = {
            PanelNavigation(
                if (searching) "Back to inbox" else context.navigationLabel,
                if (searching) ({ actions.onSearchingChange(false) }) else actions.opens.onOpenNavigation,
            )
        },
        trailingAction = {
            FilterButton(
                look.filters,
                actions.onOpenFilters,
                quickView.focusRequester(look.filters.button),
                IconButtonLook.Filled,
            )
        },
        chips = { InboxPanelChips(searchChips, search, context, dateFormatter, selection, actions, look) },
        motion = PanelMotion(look.collapse, look.expansion, expanded = look.expanded),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val pillFilter = quickView.takeIf { railShown }
            InboxHeaderField(searching, search, context, actions, look, pillFilter, Modifier.weight(1f))
            scope?.let { InboxAccountStack(it, look.collapse, actions.opens.onOpenAccounts) }
        }
    }
}

/**
 * The search pill, which is the search field itself while [searching], so nothing moves when a
 * search starts. It takes the filter button, with [filterInPill], once the pills fade on scroll; null
 * keeps the button out of the pill.
 */
@Composable
private fun InboxHeaderField(
    searching: Boolean,
    search: InboxSearch,
    context: InboxContext,
    actions: InboxPanelActions,
    look: PanelLook,
    filterInPill: Modifier?,
    modifier: Modifier,
) {
    val field = searchFieldModifier(look.searchFocused, actions.field.onFocus)
    PanelSearchPill(
        context.searchPrompt,
        onClick = { actions.onSearchingChange(true) },
        modifier = modifier,
        collapse = look.collapse,
        filter =
            filterInPill
                ?.takeUnless { searching }
                ?.let { inPill -> { FilterButton(look.filters, actions.onOpenFilters, inPill) } },
        search =
            if (searching) {
                PillSearch(search.query, { actions.onChange(search.copy(query = it)) }, actions.field.onSubmit, field)
            } else {
                null
            },
    )
}

/**
 * Gives screen readers and switch access a way to the quick view [expansion] grows, which touch
 * opens by a drag.
 */
private fun Modifier.opensQuickView(expansion: PanelExpansion?): Modifier {
    if (expansion == null) return this
    val open =
        CustomAccessibilityAction("Open quick view") {
            expansion.expandTo(GROWN_EXPANDED_STOP)
            true
        }
    return semantics { customActions = listOf(open) }
}

/**
 * Opens the filter panel; a dot shows while filters narrow the list. It is [IconButtonLook.Bare]
 * by default for the search pill, which has its own fill.
 */
@Composable
private fun FilterButton(
    filters: ActiveFilters,
    onOpenFilters: () -> Unit,
    modifier: Modifier = Modifier,
    look: IconButtonLook = IconButtonLook.Bare,
) {
    val count = filters.options.badgeCount(filters.applied)
    IconButton(
        if (count == 0) "Open filters" else "Open filters, $count active",
        onOpenFilters,
        modifier,
        look = look,
        badgeCount = count,
    ) { Symbol(Res.drawable.symbol_filter_list) }
}

/** The accounts or address whose mail the page shows; a tap opens the account switcher. */
@Composable
private fun InboxAccountStack(
    scope: MailScopeSwitch,
    collapse: () -> Float,
    onOpen: () -> Unit,
) {
    val header = scope.header
    AccountStack(header.avatars, "Showing mail from ${header.title}. Change", onOpen, collapse = collapse)
}

/**
 * The panel while rows are selected: ✕ to stop and the count. Where the page shows pills
 * ([railShown]), selection pills take their place, so the panel keeps its shape; otherwise Select
 * all sits at the header's end.
 */
@Composable
private fun SelectionPanel(
    selecting: PanelSelection,
    railShown: Boolean,
    collapse: () -> Float,
) {
    ContextPanel(
        placement = if (railShown) ChipPlacement.Overlapping else ChipPlacement.None,
        navigation = { PanelNavigation("Stop selecting", selecting.onClear, icon = PanelNavigationIcon.Close) },
        // With pills, a trailing action would join the rail as an empty cutout.
        trailingAction = if (railShown) null else ({ PanelTextAction("Select all", selecting.onSelectAll) }),
        chips = { if (railShown) SelectionPickChips(selecting.picks) },
        motion = PanelMotion(collapse),
    ) { PanelTitle("${selecting.count} selected", Modifier.padding(start = PanelTokens.titleStart)) }
}

/** Focuses a search field with the keyboard up while [active]; the user focusing or tapping it runs [onFocus]. */
@Composable
private fun searchFieldModifier(
    active: Boolean,
    onFocus: () -> Unit,
): Modifier {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val currentKeyboard by rememberUpdatedState(keyboard)
    val currentOnFocus by rememberUpdatedState(onFocus)
    LaunchedEffect(active) {
        if (active) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    return Modifier
        .focusRequester(focusRequester)
        .onFocusChanged { if (it.isFocused) onFocus() }
        // Any tap brings the keyboard, also on a field that kept its focus while the keyboard went.
        // Keyed on nothing, so a recomposition mid-tap, such as while the panel moves, cannot drop it.
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(pass = PointerEventPass.Initial)
                if (waitForUpOrCancellation(PointerEventPass.Initial) != null) {
                    currentKeyboard?.show()
                    currentOnFocus()
                }
            }
        }
}

/**
 * How the panel looks right now: [collapse] reads how far the list has collapsed it;
 * [unreadCount] shows on the Unread pill; [filters] are the page's active filters, which lead the
 * pill row and count on the filter button; [categories] are the Inbox's category pills, which lead
 * the row while they are on; [selecting] is set while rows are selected; and [searchFocused] puts
 * the keyboard in the panel's search field.
 */
data class PanelLook(
    val collapse: () -> Float = { 0f },
    val unreadCount: Int = 0,
    val filters: ActiveFilters = ActiveFilters(),
    val categories: CategoryTabs? = null,
    val selecting: PanelSelection? = null,
    val searchFocused: Boolean = false,
    val expansion: PanelExpansion? = null,
    val expanded: @Composable () -> Unit = {},
)

/**
 * This look with the panel able to grow by [expansion], showing [expanded] in the room it grows,
 * and the keyboard in its search field while [searchFocused].
 */
fun PanelLook.grownWith(
    expansion: PanelExpansion?,
    expanded: @Composable () -> Unit,
    searchFocused: Boolean,
): PanelLook = copy(searchFocused = searchFocused, expansion = expansion, expanded = expanded)

/** The selected rows' [count], what ✕ and Select all do, and the [picks] that select rows by kind. */
class PanelSelection(
    val count: Int,
    val onClear: () -> Unit,
    val onSelectAll: () -> Unit,
    val picks: List<ShownPick>,
)
