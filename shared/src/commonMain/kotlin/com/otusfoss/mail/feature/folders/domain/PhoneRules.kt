package com.otusfoss.mail.feature.folders.domain

/** What the device knows of one message when its phone rules run. */
data class MailFacts(
    val mailboxIds: Set<String>,
    val from: List<String>,
    val to: List<String>,
    val cc: List<String>,
    val subject: String,
    val listId: String?,
    /** Its keywords, which hold the markers the server adds for rules the phone cannot check itself. */
    val keywords: Set<String> = emptySet(),
)

/**
 * The notification level the first matching phone rule with a Notify action gives, in order; null
 * when none does. A rule whose result is unknown does not act, and `stop` ends the phone rules.
 */
fun List<MailRule>.notifyLevel(facts: MailFacts): NotifyLevel? {
    for (rule in filter { it.enabled && it.hasPhoneActions }.sortedBy { it.order }) {
        val matched = if (rule.phoneUsesMarker) rule.marker in facts.keywords else rule.condition.matches(facts) == true
        if (!matched) continue
        rule.actions
            .filterIsInstance<RuleAction.Notify>()
            .firstOrNull()
            ?.let { return it.level }
        if (rule.stop) return null
    }
    return null
}

/** Whether [facts] match; null when they lack what a test needs, such as a header the check did not read. */
fun Condition.matches(facts: MailFacts): Boolean? =
    when (this) {
        is Condition.AllOf -> conditions.map { it.matches(facts) }.decided(by = false)
        is Condition.AnyOf -> conditions.map { it.matches(facts) }.decided(by = true)
        is Condition.Not -> condition.matches(facts)?.not()
        is Condition.Address -> facts.addresses(field).any { match.matches(it) }
        is Condition.Header -> if (name.equals("subject", true)) match.matches(facts.subject) else null
        is Condition.MailingList -> facts.listId?.contains(listId, ignoreCase = true) ?: false
        is Condition.InFolder -> folderId in facts.mailboxIds
        else -> null
    }

/**
 * One [by] result decides the group, as a false decides "all of" and a true "any of". Otherwise
 * an unknown result leaves it unknown, and known ones give the opposite of [by].
 */
private fun List<Boolean?>.decided(by: Boolean): Boolean? =
    when {
        by in this -> by
        null in this -> null
        else -> !by
    }

private fun MailFacts.addresses(field: AddressField): List<String> =
    when (field) {
        AddressField.From -> from
        AddressField.To -> to
        AddressField.Cc -> cc
    }

private fun AddressMatch.matches(address: String): Boolean =
    when (this) {
        is AddressMatch.Exact -> address.equals(this.address, ignoreCase = true)
        is AddressMatch.Domain -> address.endsWith("@$domain", ignoreCase = true)
        is AddressMatch.LocalPart -> address.startsWith("$local@", ignoreCase = true)
    }

/** Text compares without regard to case, as Sieve's default comparator does. */
fun TextMatch.matches(text: String): Boolean? =
    when (kind) {
        MatchKind.Is -> {
            text.equals(value, ignoreCase = true)
        }

        MatchKind.Contains -> {
            text.contains(value, ignoreCase = true)
        }

        MatchKind.StartsWith -> {
            text.startsWith(value, ignoreCase = true)
        }

        MatchKind.Wildcard -> {
            PatternMatcher.of(wildcardPattern(value), ignoreCase = true).matches(text)
        }

        MatchKind.Regex -> {
            (parseRulePattern(value) as? ParsedPattern.Valid)
                ?.let { PatternMatcher.of(it.pattern, ignoreCase = true).matches(text) }
        }
    }

/** Sieve's `:matches` pattern (RFC 5228, section 2.7.1): `*` any text, `?` one character, the whole value. */
private fun wildcardPattern(wildcard: String): RulePattern =
    RulePattern.Sequence(
        listOf(RulePattern.Start) +
            wildcard.map { char ->
                when (char) {
                    '*' -> RulePattern.Repeat(RulePattern.AnyChar, 0, null)
                    '?' -> RulePattern.AnyChar
                    else -> RulePattern.Literal(char)
                }
            } +
            RulePattern.End,
    )
