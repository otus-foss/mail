package com.otusfoss.mail.feature.folders.presentation.components

import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleCheck

/**
 * The account's other rules, for a new rule's place at the end, how often its server forwards one
 * mail, how to [check] a rule with the server before it is saved, and how many Inbox and Archive
 * messages one matches, as [existingCount] says for a folder.
 */
internal data class OtherRules(
    val rules: List<MailRule>,
    /** Null when the server sets no limit. */
    val maxForwards: Int? = null,
    val check: suspend (MailRule) -> RuleCheck = { RuleCheck.Unchecked },
    val existingCount: suspend (folderId: String, FolderRule) -> Int? = { _, _ -> null },
)
