package com.otusfoss.mail.feature.folders.domain

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.BlockOutcome
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.SenderBlocks
import com.otusfoss.mail.core.messages.domain.isUsableAddress

/**
 * Blocks a sender with a folder rule that files their mail into the account's Junk folder, so the
 * server does it while the app is closed. It lives in app wiring because it joins the inbox's
 * contract to the folders feature's rules. It never replaces rules edited in another app: the
 * repository refuses that save, and only the folder page can ask the user to replace them.
 */
internal class RuleSenderBlocks(
    private val rules: FolderRuleRepository,
    private val folders: FolderRepository,
) : SenderBlocks {
    override suspend fun block(message: MailMessage): BlockOutcome {
        val address = message.sender.address.trim()
        val rule = FolderRule(RuleCondition.Address(AddressField.From, AddressMatch.Exact(address)))
        if (!address.isUsableAddress() || !rule.isWritable) return BlockOutcome.UnusableAddress
        return try {
            block(message.location.accountId, rule)
        } catch (expected: FolderStorageException) {
            BlockOutcome.Failed
        }
    }

    /** Failed when the account runs no rules or has no Junk folder. */
    private suspend fun block(
        accountId: String,
        rule: FolderRule,
    ): BlockOutcome {
        val account = rules.accounts().firstOrNull { it.accountId == accountId }?.takeIf { it.support != null }
        val junk = account?.let { junkId(accountId) }
        return when {
            account == null || junk == null -> BlockOutcome.Failed
            rule in account.rulesFor(junk) && !account.changedElsewhere -> BlockOutcome.Blocked
            else -> rules.save(account, account.rules.withAdded(junk, rule)).blockOutcome
        }
    }

    /** The Junk folder, from the folders the device kept, or the server when it kept none. */
    private suspend fun junkId(accountId: String): String? =
        folders.cachedAccounts().junkFolderId(accountId) ?: folders.accounts().junkFolderId(accountId)
}

private val RuleOutcome.blockOutcome: BlockOutcome
    get() =
        when (this) {
            RuleOutcome.Saved -> BlockOutcome.Blocked
            RuleOutcome.EditedElsewhere -> BlockOutcome.EditedElsewhere
            is RuleOutcome.Failed -> BlockOutcome.Failed
        }

private fun List<AccountFolders>.junkFolderId(accountId: String): String? =
    firstOrNull { it.accountId == accountId }
        ?.folders
        ?.firstOrNull { it.role == MailboxRole.Junk }
        ?.id
