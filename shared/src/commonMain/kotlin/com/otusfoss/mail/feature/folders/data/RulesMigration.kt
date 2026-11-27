package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.folderRuleId
import com.otusfoss.mail.feature.folders.domain.orderKey
import com.otusfoss.mail.feature.folders.domain.toCondition

/**
 * The v3 rules for a v2 block. Each folder's "any of" rules become that folder's rule on the
 * folder page, in the block's folder order, so the first folder that matches still wins. The ids
 * come from the folder ids, so two devices that migrate the same block agree.
 */
internal fun RuleBlock.toMailRules(): List<MailRule> =
    folders
        .map { folder -> folder to folder.rules.filter { it.conditions.isNotEmpty() } }
        .filter { (_, rules) -> rules.isNotEmpty() }
        .mapIndexed { index, (folder, rules) ->
            MailRule(
                id = folderRuleId(folder.id),
                rev = 1,
                order = orderKey(index.toLong()),
                condition = rules.toCondition(),
                actions = listOf(RuleAction.FileInto(folder.id)),
            )
        }
