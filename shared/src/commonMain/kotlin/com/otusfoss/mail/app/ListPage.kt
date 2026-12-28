package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.mailbox.sharedFolders
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.inScope
import com.otusfoss.mail.core.messages.presentation.ListNudge
import com.otusfoss.mail.feature.folders.presentation.components.rememberFolderNudge
import com.otusfoss.mail.feature.inbox.domain.ListKind
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.ListBase
import com.otusfoss.mail.feature.inbox.presentation.MailboxSearch
import com.otusfoss.mail.feature.inbox.presentation.QuickJumpTarget
import com.otusfoss.mail.feature.inbox.presentation.QuickViewContext
import com.otusfoss.mail.feature.inbox.presentation.defaultFolderRefs
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import com.otusfoss.mail.feature.inbox.presentation.status
import com.otusfoss.mail.feature.sidebar.presentation.sidebarMailboxes

/**
 * A list of [feed]'s mail on [page], the Inbox and every folder page alike: [base] names the list
 * and says what its search starts from, and every page gets the same Read view, filters, quick
 * view, and scope switcher. It opens the row that [MailRequests.row] asks this page for, such as a
 * tapped notification's. Only a page whose [base] has categories sorts its mail into pills and
 * offers them in the Read view.
 */
@Composable
internal fun ListPage(
    page: MailPage,
    feed: InboxFeedState,
    base: ListBase,
    states: MailStates,
    navigation: MailNavigation,
) {
    val labeled = rememberLabeled(states, feed)
    val filters = rememberPageFilters(states, page, base, feed)
    val rowLook = rememberRowLook(states)
    val messageActions = rememberMessageActions(states, feed, navigation)
    val mailboxSearch = mailboxSearch(states, base, feed)
    val searchFolders = rememberSearchFolders(base, feed, states)
    val read = rememberReadContext(states, feed, navigation, page, rowLook.own, base.categories != null)
    SoughtMailEffect(states, page, feed)
    InboxScreen(
        labeled,
        LocalDateFormatter.current,
        // A list reached from another page leads back to it instead of opening the sidebar.
        if (page.parent != null) ({ navigation.back(page) }) else navigation.openSidebar,
        feed.status(connected = states.accounts.accounts.isNotEmpty()),
        onRefresh = { states.pulled(feed) },
        context =
            InboxContext(
                defaultSearch = base.defaultSearch,
                title = base.title,
                emptyTitle = base.emptyTitle,
                emptyHint = base.emptyHint,
                emptyIcon = base.emptyIcon,
                mailboxSearch = mailboxSearch,
                pills = base.pills,
                onCompose = { navigation.go(MailPage.Compose(it, parent = page)) },
                onOpenDraft = rememberDraftOpener(states, navigation, page),
                filters = filters,
                filterOptions = rememberFilterOptions(states, base, filters.applied),
                rowLook = rowLook,
                readView = read.view(messageActions),
                previewBody = read.previewBody(),
                nudge = rememberNudge(states, labeled),
                onLoadMore = feed::loadMore,
                place = feed.place,
                folderPage = rememberFolderPage(states, navigation),
                scope = states.scopeSwitch(states.mailScope, states.chooseScope),
                quick = rememberQuickView(states, page, navigation),
                opening =
                    states.requests.row
                        ?.takeIf { it.page == page }
                        ?.opening,
                categories = base.categories,
                searchPrompt = base.searchPrompt,
                searchFolders = searchFolders,
                views = viewActions(page, states, navigation),
                navigationLabel = if (page.parent != null) "Back" else "Open navigation",
                strips = if (page == MailPage.Inbox) outOfOfficeStrips(states) else emptyList(),
            ),
        messageActions = messageActions,
    )
}

/** What pulling the list of [feed] loads again, after filing the scheduled mail that is due. */
private fun MailStates.pulled(feed: InboxFeedState) {
    compose.fileScheduled()
    feed.refresh()
    folders.all.refresh()
}

/** The offer to color one of the folders that [messages] are in. */
@Composable
private fun rememberNudge(
    states: MailStates,
    messages: List<MailMessage>,
): ListNudge? = rememberFolderNudge(states.folders.nudge, states.folders.colors, states.moveToasts.toasts, messages)

/** The page's own mailbox search, or one that loads a folder page's search into its [feed]. */
private fun mailboxSearch(
    states: MailStates,
    base: ListBase,
    feed: InboxFeedState,
): MailboxSearch =
    if (base.mailboxSearch.accounts != null) {
        base.mailboxSearch
    } else {
        MailboxSearch(
            states.list.searchMailboxes(),
            states.accounts.accounts.map { MailLocation("", it.name, it.id, it.username) },
            feed::show,
        )
    }

@Composable
private fun rememberSearchFolders(
    base: ListBase,
    feed: InboxFeedState,
    states: MailStates,
) = remember(base.kind, feed.defaultScope, states.folders.all.accounts, states.mailScope) {
    // The Inbox searches all mail; every other page searches its own first.
    if (base.kind == ListKind.Inbox) {
        emptySet()
    } else {
        feed.defaultScope.defaultFolderRefs(states.folders.all.accounts, states.mailScope)
    }
}

/**
 * What pulling a list's control panel down shows: the modules picked in settings, and Jump to
 * with the sidebar's pins in their order, leaving out the [page] the list already is.
 */
@Composable
private fun rememberQuickView(
    states: MailStates,
    page: MailPage,
    navigation: MailNavigation,
): QuickViewContext {
    val behavior = states.behavior.behavior
    val folders =
        states.folders.all.accounts
            .inScope(states.mailScope)
    val findDates = behavior.read.findDates
    val pinned =
        remember(folders, behavior.list.inbox, behavior.sidebar.layout, findDates, page, states.views.views) {
            sidebarMailboxes(folders, behavior.list.inbox, behavior.sidebar.layout, findDates, states.sidebarViews)
                .filterNot { it.pin == page.pin }
        }
    return QuickViewContext(
        behavior.list.quickView,
        pinned.map { mailbox ->
            QuickJumpTarget(mailbox.title, mailbox.icon) { navigation.go(launchPage(mailbox.pin)) }
        },
    )
}

/**
 * Opens the page of the shared folder at a lower-case path, as its sidebar entry does; null while
 * no account has that folder.
 */
@Composable
private fun rememberFolderPage(
    states: MailStates,
    navigation: MailNavigation,
): (List<String>) -> (() -> Unit)? {
    val accounts = states.folders.all.accounts
    val keys = remember(accounts) { sharedFolders(accounts).flatMap { it.flatten() }.map { it.key }.toSet() }
    return { key -> { navigation.go(MailPage.Shared(key)) }.takeIf { key in keys } }
}
