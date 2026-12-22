package com.otusfoss.mail.feature.folders.domain

/**
 * Each of a folder's chips is one v3 rule that only files into that folder, its condition one test
 * or "all of" several. The Move sheet and Block sender edit these through [withFolderRules].
 */
fun List<MailRule>.folderRules(): Map<String, List<FolderRule>> =
    mapNotNull { it.folderChip() }.groupBy({ it.first }, { it.second })

/**
 * These rules with exactly the chips of [byFolder], so a folder missing from it loses its chips. A
 * chip keeps the id and place of the one it replaces; a new one goes after every other rule. Rules
 * that are not chips stay.
 */
fun List<MailRule>.withFolderRules(byFolder: Map<String, List<FolderRule>>): List<MailRule> {
    val next = generateSequence(nextOrder()) { it + 1 }.iterator()
    val written =
        byFolder.flatMap { (folderId, chips) ->
            val old = filter { it.folderChip()?.first == folderId }
            chips
                .filter { it.conditions.isNotEmpty() }
                .mapIndexed { index, chip ->
                    MailRule(
                        id = old.getOrNull(index)?.id ?: newRuleId(),
                        rev = (old.getOrNull(index)?.rev ?: 0) + 1,
                        order = old.getOrNull(index)?.order ?: orderKey(next.next()),
                        condition = chip.toCondition(),
                        actions = listOf(RuleAction.FileInto(folderId)),
                    )
                }
        }
    return (filter { it.folderChip() == null } + written).sortedBy { it.order }
}

/**
 * Rules whose condition is "any of" groups, as earlier versions saved a folder's chips, split
 * into one rule per group. They file the same mail, and each can open in the rule editor.
 */
fun MailRule.splitGroups(): List<MailRule> {
    val parts = (condition as? Condition.AnyOf)?.conditions?.takeIf { parts -> parts.any { it is Condition.AllOf } }
    return parts?.mapIndexed { index, part ->
        copy(
            id = if (index == 0) id else "$id-$index",
            order = if (index == 0) order else "$order-$index",
            condition = part,
        )
    } ?: listOf(this)
}

/** The folder and chip this rule is on the folder page, or null when it is not a chip. */
private fun MailRule.folderChip(): Pair<String, FolderRule>? =
    filing?.takeIf { actions.size == 1 && builtIn == null && !stop }

/**
 * The folder this rule files into with its conditions as one chip, whatever else it does. Null
 * when it files nowhere or a chip cannot hold its conditions, such as "any of" several.
 */
val MailRule.filing: Pair<String, FolderRule>?
    get() =
        actions.filterIsInstance<RuleAction.FileInto>().singleOrNull()?.let { action ->
            val parts = (condition as? Condition.AllOf)?.conditions ?: listOf(condition)
            parts.map { it.toRuleCondition() }.allOrNull()?.let { action.folderId to FolderRule(it) }
        }
