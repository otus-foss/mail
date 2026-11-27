package com.otusfoss.mail.feature.folders.domain

import kotlin.random.Random

/**
 * Each of a folder's chips is one v3 rule that only files into that folder, its condition one test
 * or "all of" several. The Move sheet and Block sender edit these through [withFolderRules].
 */
fun List<MailRule>.folderRules(): Map<String, List<FolderRule>> =
    mapNotNull { it.folderChip() }.groupBy({ it.first }, { it.second })

/**
 * These rules with each folder of [byFolder] given exactly those chips. A chip keeps the id and
 * place of the one it replaces; a new one goes after every other rule.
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
    val replaced = byFolder.keys
    return (filterNot { it.folderChip()?.first in replaced } + written).sortedBy { it.order }
}

/**
 * Rules whose condition is "any of" groups, as earlier versions saved a folder's chips, split
 * into one rule per group. They file the same mail, and each can open in the rule editor.
 */
fun MailRule.splitGroups(): List<MailRule> {
    val parts = (condition as? Condition.AnyOf)?.conditions?.takeIf { parts -> parts.any { it is Condition.AllOf } }
    return parts?.mapIndexed { index, part ->
        copy(
            id =
                if (index ==
                    0
                ) {
                    id
                } else {
                    "$id-$index"
                },
            order = if (index == 0) order else "$order-$index",
            condition = part,
        )
    } ?: listOf(this)
}

/** One chip's conditions as one condition: the test itself, or all of them. */
fun FolderRule.toCondition(): Condition =
    conditions.map { it.toCondition() }.let {
        it.singleOrNull()
            ?: Condition.AllOf(it)
    }

/** A fresh rule id, unique enough that two devices never pick the same one. */
fun newRuleId(): String = "rule-" + Random.nextLong().toULong().toString(ID_RADIX)

/** Order keys are numbers written with [ORDER_DIGITS] digits, so they sort as text. */
fun orderKey(number: Long): String = number.toString().padStart(ORDER_DIGITS, '0')

fun List<MailRule>.nextOrder(): Long = (mapNotNull { it.order.toLongOrNull() }.maxOrNull() ?: -1) + 1

/** The folder and chip this rule is on the folder page, or null when it is not a chip. */
private fun MailRule.folderChip(): Pair<String, FolderRule>? {
    val folderId = (actions.singleOrNull() as? RuleAction.FileInto)?.folderId ?: return null
    if (builtIn != null || stop || !enabled) return null
    val parts = (condition as? Condition.AllOf)?.conditions ?: listOf(condition)
    return folderId to FolderRule(parts.map { it.toRuleCondition() ?: return null })
}

private fun RuleCondition.toCondition(): Condition {
    val positive =
        when (this) {
            is RuleCondition.Address -> {
                Condition.Address(field, match)
            }

            is RuleCondition.Text -> {
                TextMatch(operator.kind, value).let {
                    if (field == TextField.Subject) Condition.Header(SUBJECT, it) else Condition.Body(it)
                }
            }

            is RuleCondition.Header -> {
                Condition.Header(name, TextMatch(operator.kind, value))
            }

            is RuleCondition.MailingList -> {
                Condition.MailingList(listId)
            }

            is RuleCondition.Size -> {
                Condition.Size(over, bytes)
            }

            is RuleCondition.When -> {
                Condition.When(days, range, outside)
            }

            is RuleCondition.Spam -> {
                Condition.SpamScore(minScore)
            }
        }
    return if (negated) Condition.Not(positive) else positive
}

/** The chip for a v3 condition; null when the folder page's chips cannot show it. */
private fun Condition.toRuleCondition(negated: Boolean = false): RuleCondition? =
    when (this) {
        is Condition.Not -> if (negated) null else condition.toRuleCondition(negated = true)
        is Condition.Address -> RuleCondition.Address(field, match, negated)
        is Condition.Header -> headerCondition(negated)
        is Condition.MailingList -> RuleCondition.MailingList(listId, negated)
        is Condition.Body -> match.textOperator()?.let { RuleCondition.Text(TextField.Body, it, match.value, negated) }
        is Condition.Size -> RuleCondition.Size(over, bytes).takeUnless { negated }
        is Condition.When -> RuleCondition.When(days, range, outside).takeUnless { negated }
        is Condition.SpamScore -> RuleCondition.Spam(minScore).takeUnless { negated }
        else -> null
    }

private fun Condition.Header.headerCondition(negated: Boolean): RuleCondition? =
    if (name.equals(SUBJECT, ignoreCase = true)) {
        match.textOperator()?.let { RuleCondition.Text(TextField.Subject, it, match.value, negated) }
    } else {
        when (match.kind) {
            MatchKind.Is -> RuleCondition.Header(name, HeaderOperator.Is, match.value, negated)
            MatchKind.Contains -> RuleCondition.Header(name, HeaderOperator.Contains, match.value, negated)
            else -> null
        }
    }

private fun TextMatch.textOperator(): TextOperator? =
    when (kind) {
        MatchKind.Contains -> TextOperator.Contains
        MatchKind.StartsWith -> TextOperator.StartsWith
        MatchKind.Wildcard -> TextOperator.Matches
        else -> null
    }

private val TextOperator.kind: MatchKind
    get() =
        when (this) {
            TextOperator.Contains -> MatchKind.Contains
            TextOperator.StartsWith -> MatchKind.StartsWith
            TextOperator.Matches -> MatchKind.Wildcard
        }

private val HeaderOperator.kind: MatchKind
    get() =
        when (this) {
            HeaderOperator.Is -> MatchKind.Is
            HeaderOperator.Contains -> MatchKind.Contains
        }

private const val SUBJECT = "subject"
private const val ORDER_DIGITS = 6
private const val ID_RADIX = 36

/** The phone rule behind a folder's notification level on the folder page. */
fun folderNotifyId(folderId: String): String = "notify-$folderId"

/** The folder's notification level as its page shows it; null for the default. */
fun List<MailRule>.folderNotifyLevel(folderId: String): NotifyLevel? =
    firstOrNull { it.id == folderNotifyId(folderId) }
        ?.actions
        ?.filterIsInstance<RuleAction.Notify>()
        ?.firstOrNull()
        ?.level

/** These rules with the folder's notification level set to [level], or its rule removed for null. */
fun List<MailRule>.withFolderNotify(
    folderId: String,
    level: NotifyLevel?,
): List<MailRule> {
    val old = firstOrNull { it.id == folderNotifyId(folderId) }
    val others = filterNot { it.id == folderNotifyId(folderId) }
    val rule =
        level?.let {
            MailRule(
                id = folderNotifyId(folderId),
                rev = (old?.rev ?: 0) + 1,
                order = old?.order ?: orderKey(nextOrder()),
                condition = Condition.InFolder(folderId),
                actions = listOf(RuleAction.Notify(it)),
            )
        }
    return others + listOfNotNull(rule)
}
