package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.presentation.READ_LATER_TITLE
import com.otusfoss.mail.core.mailbox.sharedFolder
import com.otusfoss.mail.core.mailbox.sharedFolders
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.presentation.SidebarPinOption
import com.otusfoss.mail.feature.inbox.data.remindersScope
import com.otusfoss.mail.feature.inbox.presentation.ListBase
import com.otusfoss.mail.feature.inbox.presentation.conversationsScope
import com.otusfoss.mail.feature.mailsettings.presentation.screens.PinnedSettingsScreen
import com.otusfoss.mail.feature.mailsettings.presentation.screens.SidebarSettingsScreen
import com.otusfoss.mail.feature.sidebar.presentation.pinnableMailboxes

/** Sidebar settings, or its Pinned page. */
@Composable
internal fun SidebarSettingsPage(
    page: MailPage,
    states: MailStates,
    navigation: MailNavigation,
    onBack: () -> Unit,
) {
    // Not remembered: folder colors change apart from the accounts.
    val options = states.sidebarPinOptions()
    if (page == MailPage.PinnedSettings) {
        PinnedSettingsScreen(states.behavior, options, onBack)
    } else {
        SidebarSettingsScreen(
            states.behavior,
            options,
            onPinned = { navigation.go(MailPage.PinnedSettings) },
            onBack = onBack,
        )
    }
}

/** Every mailbox and saved view the sidebar can show, as Settings lists it. */
internal fun MailStates.sidebarPinOptions(): List<SidebarPinOption> =
    pinnableMailboxes(
        folders.all.accounts,
        findDates = behavior.behavior.read.findDates,
        views = sidebarViews,
    ).map { mailbox ->
        val folder = mailbox.shared
        SidebarPinOption(
            mailbox.pin,
            mailbox.title,
            mailbox.icon,
            group =
                when (mailbox.pin) {
                    is SidebarPin.View -> "Views"
                    is SidebarPin.Folder -> "Folders"
                    else -> "Mailboxes"
                },
            path = folder?.path ?: listOf(mailbox.title),
            tint = folder?.let { FolderColor.named(folders.colors.groupColorOf(it)).tint },
        )
    }

/** The list of a pinned [page]. */
@Composable
internal fun PinnedListPage(
    page: MailPage.Pinned,
    states: MailStates,
    navigation: MailNavigation,
) {
    when (page) {
        MailPage.ReadLater -> ReadLaterPage(states, navigation)
        MailPage.Conversations -> ConversationsPage(states, navigation)
        MailPage.Reminders -> RemindersPage(states, navigation)
        MailPage.Upcoming -> UpcomingPage(states, navigation)
    }
}

@Composable
private fun ReadLaterPage(
    states: MailStates,
    navigation: MailNavigation,
) {
    val folders =
        states.folders.all.accounts
            .mapNotNull { it.readLater }
    LeaveWhenGone(states.folders.all, gone = folders.isEmpty()) { navigation.go(MailPage.Inbox) }
    FeedPage(
        MailPage.ReadLater,
        folders.toScope(),
        states.folderBase(READ_LATER_TITLE),
        states,
        navigation,
    )
}

@Composable
private fun ConversationsPage(
    states: MailStates,
    navigation: MailNavigation,
) {
    FeedPage(
        MailPage.Conversations,
        conversationsScope,
        ListBase.conversations(states.behavior.behavior.list.pills),
        states,
        navigation,
    )
}

@Composable
private fun UpcomingPage(
    states: MailStates,
    navigation: MailNavigation,
) {
    val finds = states.behavior.behavior.read.findDates
    LaunchedEffect(finds) { if (!finds) navigation.go(MailPage.Inbox) }
    FeedPage(
        MailPage.Upcoming,
        MailScope.Upcoming,
        ListBase.upcoming(states.behavior.behavior.list.pills),
        states,
        navigation,
    )
}

@Composable
private fun RemindersPage(
    states: MailStates,
    navigation: MailNavigation,
) {
    FeedPage(
        MailPage.Reminders,
        remindersScope,
        ListBase.reminders(states.behavior.behavior.list.pills),
        states,
        navigation,
    )
}

/** One of the user's folders, holding each account's folder at its path. */
@Composable
internal fun SharedFolderPage(
    page: MailPage.Shared,
    states: MailStates,
    navigation: MailNavigation,
) {
    val accounts = states.folders.all.accounts
    val folder = remember(accounts, page) { sharedFolder(sharedFolders(accounts), page.key) }
    LeaveWhenGone(states.folders.all, gone = folder == null) { navigation.go(MailPage.Inbox) }
    FeedPage(
        page,
        folder?.folders.orEmpty().toScope(),
        states.folderBase(folder?.name ?: "Folder"),
        states,
        navigation,
    )
}

private fun List<MailFolder>.toScope(): MailScope =
    MailScope.Folders(map { MailScope.Folder(it.accountId, it.id) }.toSet())
