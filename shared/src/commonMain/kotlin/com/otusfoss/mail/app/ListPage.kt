package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.mailbox.sharedFolders
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.inScope
import com.otusfoss.mail.feature.folders.presentation.components.rememberFolderNudge
import com.otusfoss.mail.feature.inbox.domain.ListKind
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.ListBase
import com.otusfoss.mail.feature.inbox.presentation.MailboxSearch
import com.otusfoss.mail.feature.inbox.presentation.OpenRequest
import com.otusfoss.mail.feature.inbox.presentation.QuickJumpTarget
import com.otusfoss.mail.feature.inbox.presentation.QuickViewContext
import com.otusfoss.mail.feature.inbox.presentation.defaultFolderRefs
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import com.otusfoss.mail.feature.inbox.presentation.status
import com.otusfoss.mail.feature.sidebar.presentation.sidebarMailboxes

/**
 * A list of [feed]'s mail on [page], the Inbox and every folder page alike: [base] names the list
 * and says what its search starts from, and every page gets the same Read view, filters, quick
 * view, and scope switcher. [opening] is the row a tapped notification asks it to open. Only a
 * page whose [base] has categories sorts its mail into pills and offers them in the Read view.
 */
@Composable
internal fun ListPage(
    page: MailPage,
    feed: InboxFeedState,
    base: ListBase,
    states: MailStates,
    navigation: MailNavigation,
    opening: OpenRequest? = null,
) {
    val labeled = rememberLabeled(states, feed)
    val filters = rememberPageFilters(states, page, base, feed)
    val rowLook = rememberRowLook(states)
    val messageActions = rememberMessageActions(states, feed, navigation)
    val mailboxSearch = mailboxSearch(states, base, feed)
    val searchFolders = rememberSearchFolders(base, feed, states)
    InboxScreen(
        labeled,
        LocalDateFormatter.current,
        navigation.openSidebar,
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
                readView =
                    rememberReadView(
                        states,
                        feed,
                        navigation,
                        page,
                        messageActions,
                        rowLook.own,
                        base.categories != null,
                    ),
                nudge =
                    rememberFolderNudge(
                        states.folders.nudge,
                        states.folders.colors,
                        states.moveToasts.toasts,
                        labeled,
                    ),
                onLoadMore = feed::loadMore,
                folderPage = rememberFolderPage(states, navigation),
                scope = states.scopeSwitch(states.mailScope, states.chooseScope),
                quick = rememberQuickView(states, page, navigation),
                opening = opening,
                categories = base.categories,
                searchPrompt = base.searchPrompt,
                searchFolders = searchFolders,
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
    val pinned =
        remember(folders, behavior.list.inbox, behavior.sidebar.layout, behavior.read.findDates, page) {
            sidebarMailboxes(folders, behavior.list.inbox, behavior.sidebar.layout, behavior.read.findDates)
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
