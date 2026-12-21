package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.folderTree
import com.otusfoss.mail.core.mailbox.presentation.READ_LATER_TITLE
import com.otusfoss.mail.core.mailbox.sharedFolders
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.core.messages.presentation.shortcuts

/**
 * The account's folders that [shown] keeps as places to put mail, in tree order, in the color
 * [colorOf] gives them. The user's own folders are nested as if system folders and Read later were
 * not there.
 */
internal fun AccountFolders.moveTargets(
    colorOf: (MailFolder) -> String?,
    shown: (MailFolder) -> Boolean = { true },
): List<MoveTarget> {
    val own = folderTree { !isOwnFolder(it) }.associateBy { it.folder.id }
    val paths =
        sharedFolders(listOf(this))
            .flatMap { it.flatten() }
            .flatMap { shared -> shared.folders.map { it.id to shared.path } }
            .toMap()
    return folderTree()
        .filter { shown(it.folder) }
        .map { node ->
            val ownNode = own[node.folder.id]
            MoveTarget(
                node.folder.id,
                node.path,
                node.folder.role?.takeIf { it in SHORTCUTS },
                name = node.folder.name,
                depth = ownNode?.depth ?: 0,
                own = ownNode != null,
                path = paths[node.folder.id],
                color = colorOf(node.folder),
                accountId = accountId,
            )
        }
}

/** The folders of a rule's [account]: every one to name, and the ones the user can file into. */
class RuleFolders(
    private val account: AccountFolders?,
    colorOf: (MailFolder) -> String?,
) {
    val all: List<MoveTarget> = account?.moveTargets(colorOf).orEmpty()

    /** Inbox, Read later, then the other system folders mail can be filed into. */
    val system: List<MoveTarget>
        get() {
            val (inbox, others) = all.shortcuts().partition { it.shortcut == MailboxRole.Inbox }
            return inbox + all.filter(::isReadLater) + others
        }

    fun isReadLater(target: MoveTarget): Boolean = target.folderId == account?.readLaterId

    /** What the user calls the folder with [id]; null when the account no longer has it. */
    fun name(id: String): String? = all.firstOrNull { it.folderId == id }?.let(::nameOf)

    /** The app's name for a system folder, whatever the server calls it, else the folder's path. */
    fun nameOf(target: MoveTarget): String =
        if (isReadLater(target)) {
            READ_LATER_TITLE
        } else {
            account?.folder(target.folderId)?.role?.title ?: target.label
        }
}

fun AccountFolders?.ruleFolders(colorOf: (MailFolder) -> String?): RuleFolders = RuleFolders(this, colorOf)

/** The system folders one action files a message into. */
private val SHORTCUTS = setOf(MailboxRole.Inbox, MailboxRole.Archive, MailboxRole.Junk, MailboxRole.Trash)
