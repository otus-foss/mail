package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.domain.inScope
import com.otusfoss.mail.core.messages.presentation.EditedList
import com.otusfoss.mail.core.messages.presentation.FolderCleanup
import com.otusfoss.mail.core.messages.presentation.FolderEmptying
import com.otusfoss.mail.core.messages.presentation.MailEdits
import com.otusfoss.mail.core.messages.presentation.delete
import com.otusfoss.mail.core.messages.presentation.empty
import com.otusfoss.mail.core.messages.presentation.notSpam

/**
 * Not spam, deleting for good, and emptying Spam and Trash where the folders allow them, as [edits]
 * that show at once; messages the server keeps come back, with a notice.
 */
internal class FolderCleaning(
    private val folders: FoldersState,
    private val edits: MailEdits,
) {
    /** The cleanup actions for the messages [feed] shows, from the accounts [showFrom] allows. */
    fun cleanup(
        feed: EditedList,
        showFrom: () -> MailScopeChoice,
    ): FolderCleanup =
        FolderCleanup(
            role = ::role,
            listRole = { listRole(shownFolders(feed.mailScope, showFrom())) },
            // Spam keywords change only where the folder allows marks; the move happens either way.
            onNotSpam = { message, inbox ->
                edits.notSpam(feed, message, inbox, keywords = folders.rightsOf(message).maySetKeywords)
            },
            canDelete = ::canDelete,
            onDelete = { edits.delete(feed, it) },
            emptying = {
                showFrom()
                    .takeUnless { it is MailScopeChoice.Address }
                    ?.let { emptying(feed, shownFolders(feed.mailScope, it)) }
            },
            barRole = {
                // Without Empty, a Spam or Trash bar has no main button, so the usual one shows.
                listRole(shownFolders(feed.mailScope, showFrom()))
                    .takeUnless { it?.isBin == true && showFrom() is MailScopeChoice.Address }
            },
        )

    private fun role(message: MailMessage): MailboxRole? =
        folders.folder(message.location.accountId, message.location.mailboxId)?.role

    private fun listRole(shown: List<MailFolder>): MailboxRole? =
        shown
            .map { it.role }
            .distinct()
            .singleOrNull()

    /** Only loaded mail has a server id, and the folder must let messages leave. */
    private fun canDelete(message: MailMessage): Boolean =
        message.emailId.isNotEmpty() &&
            role(message)?.isBin == true &&
            folders.rightsOf(message).mayRemoveItems

    /**
     * Empties a Spam or Trash list's folders that let their messages leave; no other list. A list of
     * one address is not offered this, since a folder has no address and would lose unshown mail.
     */
    private fun emptying(
        feed: EditedList,
        shown: List<MailFolder>,
    ): FolderEmptying? {
        val role = listRole(shown)?.takeIf { it.isBin } ?: return null
        return shown
            .filter { it.rights.mayRemoveItems }
            .takeIf { it.isNotEmpty() }
            ?.let { folders -> FolderEmptying(role, folders.sumOf(MailFolder::total)) { edits.empty(feed, folders) } }
    }

    /**
     * The loaded folders [mailScope] reads, when it names them by role or id. A role takes in only
     * the accounts [choice] shows, so emptying leaves the mail of hidden accounts alone.
     */
    private fun shownFolders(
        mailScope: MailScope,
        choice: MailScopeChoice,
    ): List<MailFolder> =
        when (mailScope) {
            is MailScope.Role -> {
                folders.accounts
                    .inScope(choice)
                    .flatMap { it.folders }
                    .filter { it.role == mailScope.role }
            }

            is MailScope.Folder -> {
                listOfNotNull(folders.folder(mailScope.accountId, mailScope.folderId))
            }

            is MailScope.Folders -> {
                mailScope.folders.mapNotNull { folders.folder(it.accountId, it.folderId) }
            }

            MailScope.AllMail, MailScope.AllMailboxes, MailScope.Upcoming, MailScope.Reminders -> {
                emptyList()
            }

            is MailScope.Mailboxes, is MailScope.Roles -> {
                emptyList()
            }
        }
}
