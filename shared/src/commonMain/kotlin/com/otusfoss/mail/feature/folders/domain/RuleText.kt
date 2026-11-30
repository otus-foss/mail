package com.otusfoss.mail.feature.folders.domain

/**
 * Whether this text can go into a rule as written. Sieve reads `${…}` inside a string as an
 * encoded character (RFC 5228, section 2.4.2.4) or a variable (RFC 5229), so `${hex:2a}` becomes
 * `*` and `boss${1}@corp.example` becomes `boss@corp.example`. Stalwart does so even when the
 * script requires neither extension, and any server does once the user's own script requires one.
 * Sieve has no escape for it, so text that holds `$` and `{` with only backslashes or control
 * characters between them, which the writer and the server drop, is never written.
 */
fun String.isRuleText(): Boolean = !EXPANSION.containsMatchIn(this)

/** Whether every text [condition][RuleCondition] holds can be written; see [isRuleText]. */
val RuleCondition.isWritable: Boolean
    get() = texts.all { it.isRuleText() }

val FolderRule.isWritable: Boolean
    get() = conditions.all { it.isWritable }

private val RuleCondition.texts: List<String>
    get() =
        when (this) {
            is RuleCondition.Address -> listOf(match.value)
            is RuleCondition.Text -> listOf(value)
            is RuleCondition.Header -> listOf(name, value)
            is RuleCondition.MailingList -> listOf(listId)
            is RuleCondition.Size, is RuleCondition.When, is RuleCondition.Spam -> emptyList()
        }

private val EXPANSION = Regex("\\$[\\\\\\u0000-\\u001F]*\\{")
