package com.otusfoss.mail.feature.folders.domain

/** One chip's conditions as one condition: the test itself, or all of them. */
fun FolderRule.toCondition(): Condition =
    conditions.map { it.toCondition() }.let { it.singleOrNull() ?: Condition.AllOf(it) }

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
internal fun Condition.toRuleCondition(negated: Boolean = false): RuleCondition? =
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
    if (isSubject) {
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
