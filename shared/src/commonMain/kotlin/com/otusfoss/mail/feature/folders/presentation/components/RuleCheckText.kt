package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleCheck
import com.otusfoss.mail.feature.folders.domain.RuleFailure
import com.otusfoss.mail.feature.folders.presentation.message
import kotlinx.coroutines.delay

/**
 * What the server says about [rule], asked with [check] once the rule has stayed the same for a
 * moment, so typing does not send a request per letter. Unchecked while there is no rule.
 */
@Composable
internal fun rememberRuleCheck(
    rule: MailRule?,
    check: suspend (MailRule) -> RuleCheck,
): RuleCheck {
    var result by remember { mutableStateOf<RuleCheck>(RuleCheck.Unchecked) }
    // The rule's id and order are new on every draft, so only what it does starts a check.
    val asked = rule?.let { it.condition to it.actions }
    LaunchedEffect(asked) {
        result = RuleCheck.Unchecked
        if (rule == null) return@LaunchedEffect
        delay(CHECK_DELAY_MS)
        result = check(rule)
    }
    return result
}

/** Saving fails for a rule the server lacks extensions for or refuses, so it waits for a fix. */
internal val RuleCheck.allowsSave: Boolean
    get() = this is RuleCheck.Fine || this is RuleCheck.Unchecked

/** The editor's note for this check; null when there is nothing to say. */
internal fun RuleCheck.text(): String? =
    when (this) {
        is RuleCheck.Missing -> "Your server can't ${extensions.map(::ability).distinct().joinToString(" or ")}."
        is RuleCheck.Refused -> listOfNotNull("Your server refuses this rule.", detail).joinToString(" ")
        RuleCheck.UnwritableText -> RuleFailure.UnwritableText.message()
        RuleCheck.Fine, RuleCheck.Unchecked -> null
    }

/** What a Sieve extension lets a rule do, worded for the user. */
private fun ability(extension: String): String =
    when (extension) {
        "body" -> "check the message text"
        "extlists" -> "look up your contacts"
        "imap4flags" -> "mark, flag, or label mail"
        "copy" -> "file copies or forward mail"
        "date", "relational" -> "check when mail arrives"
        "mime" -> "check attachments"
        "spamtest", "spamtestplus" -> "read spam scores"
        "fileinto", "mailbox", "mailboxid" -> "file mail into folders"
        "regex" -> "match patterns"
        else -> "run the Sieve extension $extension"
    }

private const val CHECK_DELAY_MS = 700L
