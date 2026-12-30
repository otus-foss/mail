package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.FolderAncestry
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.folderTree
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.feature.read.presentation.components.NewFolderSheet

/** The folders of the Read view: each account's from [account], with the colors [colorOf] names. */
fun readFolders(
    account: (accountId: String) -> AccountFolders?,
    colorOf: (MailFolder) -> String?,
    newFolder: NewFolderSheet?,
): ReadFolders =
    ReadFolders(
        of = { message -> account(message.location.accountId)?.messageFolders(colorOf).orEmpty() },
        newFolder = newFolder,
        oneEach = { message -> account(message.location.accountId)?.limits?.maxFoldersPerMessage == 1 },
    )

/** The account's folders in tree order, each with its full path and saved color. */
internal fun AccountFolders.messageFolders(colorOf: (MailFolder) -> String?): List<MessageFolder> {
    val ancestry = FolderAncestry(folders)
    return folderTree().map { node ->
        val counts = ancestry.countingRole(node.folder)
        MessageFolder(node.folder.id, node.path, node.folder.role, colorOf(node.folder), node.readLater, counts)
    }
}
