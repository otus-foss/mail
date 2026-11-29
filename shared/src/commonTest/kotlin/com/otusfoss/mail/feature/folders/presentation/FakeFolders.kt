package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.feature.folders.domain.FolderOutcome
import com.otusfoss.mail.feature.folders.domain.FolderPlacement
import com.otusfoss.mail.feature.folders.domain.FolderRepository

/** Folders of [accounts] where every change works, and a new folder gets the id M9. */
internal open class FakeFolders(
    private val accounts: List<AccountFolders> = emptyList(),
) : FolderRepository {
    override suspend fun accounts() = accounts

    override suspend fun create(
        accountId: String,
        name: String,
        parentId: String?,
    ): FolderOutcome = FolderOutcome.Done("M9")

    override suspend fun rename(
        folder: MailFolder,
        name: String,
    ): FolderOutcome = FolderOutcome.Done(folder.id)

    override suspend fun place(placement: FolderPlacement): FolderOutcome = FolderOutcome.Done(placement.folder.id)

    override suspend fun delete(folder: MailFolder): FolderOutcome = FolderOutcome.Done(folder.id)
}

/** Ada's account with a folder for each of [ids], named after its id, each with [unread] unread emails. */
internal fun folders(
    vararg ids: String,
    unread: Long = 0,
) = listOf(AccountFolders("ada", "Ada", ids.map { MailFolder("ada", it, it, unread = unread) }))
