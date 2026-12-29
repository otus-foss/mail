package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.feature.folders.presentation.FoldersState
import com.otusfoss.mail.feature.sidebar.presentation.pinnableMailboxes
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first

/**
 * The page of the sidebar mailbox [choice], which Mail also opens on before the folders have
 * loaded. Only a system folder whose role Mail does not combine has no page, so it opens the Inbox.
 */
internal fun launchPage(choice: SidebarPin): MailPage =
    when (choice) {
        SidebarPin.Inbox -> MailPage.Inbox
        SidebarPin.ReadLater -> MailPage.ReadLater
        SidebarPin.Conversations -> MailPage.Conversations
        SidebarPin.Reminders -> MailPage.Reminders
        SidebarPin.Subscriptions -> MailPage.Subscriptions
        SidebarPin.Contacts -> MailPage.Contacts
        SidebarPin.Upcoming -> MailPage.Upcoming
        is SidebarPin.Role -> combinedPage(choice.role)
        is SidebarPin.Folder -> MailPage.Shared(choice.key)
        is SidebarPin.View -> MailPage.View(choice.id)
    }

/** The chosen start page, or the Inbox while it is Upcoming and Find dates in mail is off. */
internal val MailBehavior.startChoice: SidebarPin
    get() = sidebar.startPage.takeIf { read.findDates || it != SidebarPin.Upcoming } ?: SidebarPin.Inbox

/**
 * The page on screen, which Mail opens as [launchPage] of [start]. A recreated activity, as after a
 * theme change, goes on with the same page, a draft included. When the system ended the app in between,
 * the page is what [MailPageSaver] restores.
 */
@Composable
internal fun rememberPage(start: SidebarPin): MutableState<MailPage> {
    var saved by rememberSaveable(stateSaver = MailPageSaver) { mutableStateOf(launchPage(start)) }
    val page = retain { mutableStateOf(saved) }
    // Collected, not read in composition: a turn no longer rebuilds Mail, which used to bring `saved` up to date.
    LaunchedEffect(page) { snapshotFlow { page.value }.collect { saved = it } }
    return page
}

/**
 * The page Mail opens on for [choice] once [accounts] have loaded: the sidebar mailbox's page, or
 * the Inbox when no account has that mailbox any more, such as a renamed folder. A view's page
 * needs no account, and leaves for the Inbox itself once the view is gone.
 */
internal fun startPage(
    choice: SidebarPin,
    accounts: List<AccountFolders>,
): MailPage =
    if (choice is SidebarPin.View || pinnableMailboxes(accounts).any { it.pin == choice }) {
        launchPage(choice)
    } else {
        MailPage.Inbox
    }

/**
 * Opens Inbox through [show] when the first folder load of this launch finds that no account has
 * [choice], while [current] still shows the page Mail opened on. An account that failed to load may
 * still have it, so the page stays. Each launch checks once; a recreated activity does not.
 */
@Composable
internal fun StartPageFallback(
    choice: SidebarPin,
    folders: FoldersState,
    current: () -> MailPage,
    show: (MailPage) -> Unit,
) {
    var checked by rememberSaveable { mutableStateOf(choice == SidebarPin.Inbox) }
    if (checked) return
    LaunchedEffect(folders) {
        snapshotFlow { folders.loading }
            .dropWhile { loading -> !loading }
            .first { loading -> !loading }
        checked = true
        val accounts = folders.accounts
        if (accounts.none { it.failure != null } && current() == launchPage(choice)) show(startPage(choice, accounts))
    }
}

/** The sidebar mailbox this page is, or null for a page the sidebar does not list, such as Settings. */
internal val MailPage.pin: SidebarPin?
    get() =
        when (this) {
            MailPage.Inbox -> SidebarPin.Inbox
            MailPage.ReadLater -> SidebarPin.ReadLater
            MailPage.Conversations -> SidebarPin.Conversations
            MailPage.Reminders -> SidebarPin.Reminders
            MailPage.Subscriptions -> SidebarPin.Subscriptions
            MailPage.Contacts -> SidebarPin.Contacts
            MailPage.Upcoming -> SidebarPin.Upcoming
            is MailPage.Combined -> SidebarPin.Role(role)
            is MailPage.Shared -> SidebarPin.Folder(key)
            is MailPage.View -> SidebarPin.View(id)
            else -> null
        }
