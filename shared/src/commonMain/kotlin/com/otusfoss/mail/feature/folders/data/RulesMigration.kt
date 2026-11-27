package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.HeaderOperator
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RuleCondition
import com.otusfoss.mail.feature.folders.domain.TextField
import com.otusfoss.mail.feature.folders.domain.TextMatch
import com.otusfoss.mail.feature.folders.domain.TextOperator

/**
 * The v3 rules for a v2 block. Each folder's "any of" rules become one arrival rule that files
 * into the folder, in the block's folder order, so the first folder that matches still wins. The
 * rule ids come from the folder ids, so two devices that migrate the same block agree.
 */
internal fun RuleBlock.toMailRules(): List<MailRule> =
    folders
        .filter { folder -> folder.rules.any { it.conditions.isNotEmpty() } }
        .mapIndexed { index, folder ->
            MailRule(
                id = "v2-${folder.id}",
                rev = 1,
                order = index.toString().padStart(ORDER_DIGITS, '0'),
                condition = anyOf(folder.rules.filter { it.conditions.isNotEmpty() }.map { it.toCondition() }),
                actions = listOf(RuleAction.FileInto(folder.id)),
            )
        }

private fun FolderRule.toCondition(): Condition =
    conditions.map { it.toCondition() }.let { it.singleOrNull() ?: Condition.AllOf(it) }

private fun anyOf(conditions: List<Condition>): Condition = conditions.singleOrNull() ?: Condition.AnyOf(conditions)

private fun RuleCondition.toCondition(): Condition {
    val positive =
        when (this) {
            is RuleCondition.Address -> Condition.Address(field, match)
            is RuleCondition.Text -> text()
            is RuleCondition.Header -> Condition.Header(name, TextMatch(operator.kind, value))
            is RuleCondition.MailingList -> Condition.MailingList(listId)
            is RuleCondition.Size -> Condition.Size(over, bytes)
            is RuleCondition.When -> Condition.When(days, range, outside)
            is RuleCondition.Spam -> Condition.SpamScore(minScore)
        }
    return if (negated) Condition.Not(positive) else positive
}

private fun RuleCondition.Text.text(): Condition {
    val match = TextMatch(operator.kind, value)
    return when (field) {
        TextField.Subject -> Condition.Header("subject", match)
        TextField.Body -> Condition.Body(match)
    }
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

/** Enough digits that rules sort by their number as text. */
private const val ORDER_DIGITS = 6
