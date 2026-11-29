package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.domain.ParsedPattern
import com.otusfoss.mail.feature.folders.domain.RuleCondition
import com.otusfoss.mail.feature.folders.domain.RuleSupport
import com.otusfoss.mail.feature.folders.domain.TextMatch
import com.otusfoss.mail.feature.folders.domain.parseRulePattern

/**
 * The Sieve test for a v3 condition, or null when it cannot be written: a phone-only test, or a
 * pattern that is not portable. Tests the v2 model also has reuse its writer. Text compares
 * without regard to case, as Sieve's default comparator does, and so does a regex.
 */
internal fun Condition.sieveTest(zone: String): String? =
    when (this) {
        is Condition.AllOf -> {
            conditions.ifEmpty { return null }.map { it.sieveTest(zone) ?: return null }.let(::allOf)
        }

        is Condition.AnyOf -> {
            conditions.ifEmpty { return null }.map { it.sieveTest(zone) ?: return null }.let(::anyOf)
        }

        is Condition.Not -> {
            condition.sieveTest(zone)?.let { "not $it" }
        }

        is Condition.Address -> {
            RuleCondition.Address(field, match).test(zone)
        }

        is Condition.Header -> {
            match.sieve()?.let { (tag, key) -> "header $tag ${sieveString(oneLine(name))} ${sieveString(key)}" }
        }

        is Condition.MailingList -> {
            RuleCondition.MailingList(listId).test(zone)
        }

        is Condition.Body -> {
            match.sieve()?.let { (tag, key) -> "body :text $tag ${sieveString(key)}" }
        }

        is Condition.Attachment -> {
            attachmentTest()
        }

        is Condition.Size -> {
            RuleCondition.Size(over, bytes).test(zone)
        }

        is Condition.When -> {
            RuleCondition.When(days, range, outside).test(zone)
        }

        Condition.KnownSender -> {
            "address :list \"from\" ${sieveString(ALL_CONTACTS)}"
        }

        is Condition.SpamScore -> {
            RuleCondition.Spam(minScore).test(zone)
        }

        is Condition.InFolder, is Condition.InCategory, is Condition.HasRelevance -> {
            null
        }
    }

/** The Sieve extensions a leaf's test needs (RFC 5228 and the extensions it names). */
internal fun Condition.Leaf.sieveExtensions(support: RuleSupport): List<String> =
    when (this) {
        is Condition.Header -> {
            match.extensions()
        }

        is Condition.Body -> {
            listOf("body") + match.extensions()
        }

        is Condition.Attachment -> {
            listOf("mime") + listOfNotNull(type, name).flatMap { it.extensions() }
        }

        Condition.KnownSender -> {
            listOf("extlists")
        }

        is Condition.When -> {
            listOf("date") + listOfNotNull("relational".takeIf { range != null })
        }

        is Condition.SpamScore -> {
            listOf(
                if ("spamtest" in support.extensions) "spamtest" else "spamtestplus",
                "relational",
                "comparator-i;ascii-numeric",
            )
        }

        else -> {
            emptyList()
        }
    }

/** One test per attachment part (RFC 5703, section 4): its media type, its file name, or both. */
private fun Condition.Attachment.attachmentTest(): String? {
    // Two `:anychild` tests could each match a different part, so a type and a name together would
    // match more mail than the rule says. They wait for `foreverypart`.
    if (type != null && name != null) return null
    val typeTest = type?.let { mimeTest(":contenttype", "content-type", it) ?: return null }
    val nameTest = name?.let { mimeTest(":param \"filename\"", "content-disposition", it) ?: return null }
    val tests = listOfNotNull(typeTest, nameTest)
    return tests.singleOrNull() ?: allOf(tests)
}

private fun mimeTest(
    part: String,
    header: String,
    match: TextMatch,
): String? =
    match.sieve()?.let { (tag, key) ->
        "header :mime :anychild $part $tag ${sieveString(header)} ${sieveString(key)}"
    }

/** The match tag and key. Null for a pattern Sieve cannot hold the same way. */
private fun TextMatch.sieve(): Pair<String, String>? {
    val text = oneLine(value)
    return when (kind) {
        MatchKind.Is -> {
            ":is" to text
        }

        MatchKind.Contains -> {
            ":contains" to text
        }

        MatchKind.StartsWith -> {
            ":matches" to literalWildcards(text) + "*"
        }

        MatchKind.Wildcard -> {
            ":matches" to text
        }

        MatchKind.Regex -> {
            (parseRulePattern(value) as? ParsedPattern.Valid)
                ?.let { sieveRegex(it.pattern, ignoreCase = true) }
                ?.let { ":regex" to it }
        }
    }
}

private fun TextMatch.extensions(): List<String> = listOfNotNull("regex".takeIf { kind == MatchKind.Regex })

/** Stalwart's name for every address book of the account (RFC 6134 lists, `:addrbook:default`). */
private const val ALL_CONTACTS = "urn:ietf:params:sieve:addrbook:default"
