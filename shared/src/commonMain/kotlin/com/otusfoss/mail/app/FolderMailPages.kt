package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.ListKind

/** The pages that list the mail in some folders. */
@Composable
internal fun FolderMailPage(
    page: MailPage.FolderMail,
    states: MailStates,
    navigation: MailNavigation,
) {
    when (page) {
        is MailPage.Folder -> FolderPage(page, states, navigation)
        is MailPage.Combined -> CombinedPage(page, states, navigation)
        MailPage.ReadLater -> ReadLaterPage(states, navigation)
        is MailPage.Shared -> SharedFolderPage(page, states, navigation)
    }
}

@Composable
private fun CombinedPage(
    page: MailPage.Combined,
    states: MailStates,
    navigation: MailNavigation,
) {
    FeedPage(
        page,
        MailScope.Role(page.role),
        states.folderBase(page.role.title, ListKind.of(page.role)),
        states,
        navigation,
    )
}

@Composable
private fun FolderPage(
    page: MailPage.Folder,
    states: MailStates,
    navigation: MailNavigation,
) {
    val folder = states.folders.all.folder(page.accountId, page.folderId)
    LeaveWhenGone(states.folders.all, gone = folder == null, page.accountId) { navigation.go(MailPage.Inbox) }
    FeedPage(
        page,
        MailScope.Folder(page.accountId, page.folderId),
        states.folderBase(folder?.name ?: "Folder", ListKind.of(folder?.role)),
        states,
        navigation,
    )
}
