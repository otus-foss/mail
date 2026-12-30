package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.settings.domain.FilterLayout
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.presentation.InboxPills
import com.otusfoss.mail.feature.inbox.domain.ListKind
import com.otusfoss.mail.feature.inbox.domain.SavedView
import com.otusfoss.mail.feature.inbox.domain.SavedViewStore
import com.otusfoss.mail.feature.inbox.presentation.InboxFilterState
import com.otusfoss.mail.feature.inbox.presentation.ListBase
import com.otusfoss.mail.feature.inbox.presentation.ViewActions
import com.otusfoss.mail.feature.inbox.presentation.filterOptions
import com.otusfoss.mail.feature.inbox.presentation.mailScope
import com.otusfoss.mail.feature.inbox.presentation.screens.ViewEditorScreen
import com.otusfoss.mail.feature.mailsettings.presentation.components.PillsSheet
import com.otusfoss.mail.feature.sidebar.presentation.SidebarView

/** The saved views' pages: a view's list and its editor. */
@Composable
internal fun ViewPages(
    page: MailPage,
    states: MailStates,
    navigation: MailNavigation,
) {
    when (page) {
        is MailPage.View -> ViewPage(page, states, navigation)
        is MailPage.ViewEditor -> ViewEditorPage(page, states, navigation)
        else -> Unit
    }
}

/** A saved view's list, or the Inbox once the view is gone. */
@Composable
private fun ViewPage(
    page: MailPage.View,
    states: MailStates,
    navigation: MailNavigation,
) {
    val view = rememberView(page.id, states, navigation) ?: return
    val list = states.behavior.behavior.list
    // An edited view starts afresh. Its stored text is the key, because Compose finds saved state by
    // the key's hash, which must be the same after the process ends.
    key(SavedViewStore.value.encode(view)) {
        val pills = InboxPills(list.pills, views = states.viewPills)
        FeedPage(page, view.scope(list.inbox.mailScope()), ListBase.view(view, pills), states, navigation)
    }
}

/** The view's editor. Its edits stay with the open page, so leaving without Save drops them. */
@Composable
private fun ViewEditorPage(
    page: MailPage.ViewEditor,
    states: MailStates,
    navigation: MailNavigation,
) {
    val current = rememberView(page.id, states, navigation) ?: return
    // The page slides away after Save or Delete, still showing the view it opened with.
    val view = remember { current }
    val scope = rememberCoroutineScope()
    val filters =
        remember { InboxFilterState(view.filters, scope, findPeople = states.list.filterLookups::findPeople) }
    ViewEditorScreen(
        view,
        filters,
        // Every account and filter, whatever "Show mail from" and the panel's own settings leave out.
        filterOptions(
            states.folders.all.accounts,
            states.accountAddresses(),
            MailScopeChoice.All,
            { FolderColor.named(states.folders.colors.colorOf(it)) },
            ListKind.View,
            FilterLayout(),
        ).copy(bins = true),
        LocalDateFormatter.current,
        onSave = {
            states.saveView(it)
            navigation.back(page)
        },
        onDelete = {
            navigation.go(MailPage.Inbox)
            states.deleteView(view)
        },
        onBack = { navigation.back(page) },
    )
}

/**
 * The view with [id], or null when there is none. A view that is gone opens the Inbox, and the last
 * one shown stays while its page leaves.
 */
@Composable
private fun rememberView(
    id: String,
    states: MailStates,
    navigation: MailNavigation,
): SavedView? {
    val found = states.views.of(id)
    var shown by remember { mutableStateOf(found) }
    if (found != null) shown = found
    LaunchedEffect(found == null) { if (found == null) navigation.go(MailPage.Inbox) }
    return shown
}

/** What the filter panel on [page] does with views: a saved one opens, pinned last in the sidebar. */
@Composable
internal fun rememberViewActions(
    page: MailPage,
    pills: InboxPills,
    states: MailStates,
    navigation: MailNavigation,
): ViewActions {
    var editingPills by rememberSaveable { mutableStateOf(false) }
    if (editingPills) PillsSheet(states.behavior, pills) { editingPills = false }
    val current = page as? MailPage.View
    return ViewActions(
        onSave = { view, pin ->
            states.saveView(view)
            states.behavior.update { it.withNewView(view.id, pin) }
            navigation.go(MailPage.View(view.id))
        },
        onEdit = current?.let { { navigation.go(MailPage.ViewEditor(it.id)) } },
        onEditPills = if (page == MailPage.Inbox) ({ editingPills = true }) else null,
        selected = current?.let { InboxPill.View(it.id) },
        onSelect = { pill ->
            if (pill.id == current?.id) {
                navigation.go(MailPage.Inbox)
            } else {
                val target = MailPage.View(pill.id)
                states.list.pageFilters.forget(target)
                navigation.openSavedView(target)
            }
        },
    )
}

internal val MailStates.viewPills: Map<InboxPill.View, String>
    get() = views.views.associate { InboxPill.View(it.id) to it.name }

/** The saved views as the sidebar and its settings list them. */
internal val MailStates.sidebarViews: List<SidebarView>
    get() = views.views.map { SidebarView(it.id, it.name) }

/** Saves [view], whose page then opens on its filters instead of those last applied there. */
private fun MailStates.saveView(view: SavedView) {
    views.save(view)
    list.pageFilters.forget(MailPage.View(view.id))
}

private fun MailStates.deleteView(view: SavedView) {
    views.delete(view.id)
    list.pageFilters.forget(MailPage.View(view.id))
    behavior.update { it.withoutView(view.id) }
}
