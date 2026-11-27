package com.otusfoss.mail.feature.folders.domain

/**
 * The folder page shows and edits one v3 rule per folder: the rule [folderRuleId] names, which
 * only files into that folder and whose condition the folder page's chips can show. Rules made on
 * the Rules page are left alone here, and so is a folder's rule once it no longer fits the chips.
 */
fun folderRuleId(folderId: String): String = "folder-$folderId"

/** Each folder's rules as the folder page shows them. */
fun List<MailRule>.folderRules(): Map<String, List<FolderRule>> =
    mapNotNull { rule -> rule.folderView()?.let { rule.folderId() to it } }
        .filter { (folderId, _) -> folderId != null }
        .associate { (folderId, rules) -> folderId!! to rules }

/**
 * These rules with the folder page's [byFolder] in place of each folder's own rule. A folder
 * whose rule the page cannot show keeps it. A new folder rule goes after every other rule, and
 * one left without chips is removed.
 */
fun List<MailRule>.withFolderRules(byFolder: Map<String, List<FolderRule>>): List<MailRule> {
    val shown = folderRules()
    val touched = byFolder.keys.filter { it in shown || none { rule -> rule.id == folderRuleId(it) } }
    val kept = filterNot { rule -> touched.any { rule.id == folderRuleId(it) } }
    val next = generateSequence(nextOrder()) { it + 1 }.iterator()
    val written =
        touched.mapNotNull { folderId ->
            val rules = byFolder.getValue(folderId).filter { it.conditions.isNotEmpty() }
            val old = firstOrNull { it.id == folderRuleId(folderId) }
            rules.takeIf { it.isNotEmpty() }?.let {
                MailRule(
                    id = folderRuleId(folderId),
                    rev = (old?.rev ?: 0) + 1,
                    order = old?.order ?: orderKey(next.next()),
                    condition = it.toCondition(),
                    actions = listOf(RuleAction.FileInto(folderId)),
                    enabled = old?.enabled ?: true,
                )
            }
        }
    return (kept + written).sortedBy { it.order }
}

/** A folder's v2-shaped rules as one condition: any of them, each all of its conditions. */
fun List<FolderRule>.toCondition(): Condition =
    map { rule -> rule.conditions.map { it.toCondition() }.let { it.singleOrNull() ?: Condition.AllOf(it) } }
        .let { it.singleOrNull() ?: Condition.AnyOf(it) }

/** Order keys are numbers written with [ORDER_DIGITS] digits, so they sort as text. */
fun orderKey(number: Long): String = number.toString().padStart(ORDER_DIGITS, '0')

fun List<MailRule>.nextOrder(): Long = (mapNotNull { it.order.toLongOrNull() }.maxOrNull() ?: -1) + 1

private fun MailRule.folderId(): String? =
    (actions.singleOrNull() as? RuleAction.FileInto)?.folderId?.takeIf { id == folderRuleId(it) }

private fun MailRule.folderView(): List<FolderRule>? {
    if (folderId() == null || builtIn != null || stop) return null
    val anyOf = (condition as? Condition.AnyOf)?.conditions ?: listOf(condition)
    return anyOf.map { part ->
        val allOf = (part as? Condition.AllOf)?.conditions ?: listOf(part)
        FolderRule(allOf.map { it.toRuleCondition() ?: return null })
    }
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
