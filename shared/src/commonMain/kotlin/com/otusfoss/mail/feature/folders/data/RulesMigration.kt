package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.orderKey
import com.otusfoss.mail.feature.folders.domain.toCondition

/**
 * The v3 rules for a v2 block: one filing rule per chip, in the block's folder order, so the first
 * folder that matches still wins. The ids come from the folder ids, so two devices that migrate
 * the same block agree.
 */
internal fun RuleBlock.toMailRules(): List<MailRule> =
    folders
        .flatMap { folder ->
            folder.rules
                .filter { it.conditions.isNotEmpty() }
                .mapIndexed { index, chip -> Triple(folder.id, index, chip) }
        }.mapIndexed { order, (folderId, index, chip) ->
            MailRule(
                id = "folder-$folderId-$index",
                rev = 1,
                order = orderKey(order.toLong()),
                condition = chip.toCondition(),
                actions = listOf(RuleAction.FileInto(folderId)),
            )
        }
