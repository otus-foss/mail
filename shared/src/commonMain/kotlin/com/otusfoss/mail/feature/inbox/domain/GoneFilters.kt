package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.messages.domain.FolderRef

/**
 * What saved filters name that no longer exists among [accounts], such as a deleted folder. Nothing
 * counts as gone before the accounts have loaded, nor a folder of an account that failed to load.
 */
data class GoneFilters(
    private val accounts: List<AccountFolders> = emptyList(),
) {
    fun account(id: String): Boolean = accounts.isNotEmpty() && accounts.none { it.accountId == id }

    fun folder(ref: FolderRef): Boolean =
        account(ref.loginId) ||
            accounts.any { it.accountId == ref.loginId && it.failure == null && it.folder(ref.mailboxId) == null }
}

/** These filters without the accounts and folders that are [gone], so the others still find mail. */
fun InboxFilters.without(gone: GoneFilters): InboxFilters =
    copy(
        account = account?.takeUnless(gone::account),
        folders = folders.filterNot(gone::folder).toSet(),
        sentTo = sentTo.filterNot { gone.account(it.accountId) }.toSet(),
    )
