package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RulePhase
import com.otusfoss.mail.feature.folders.domain.RuleSupport
import com.otusfoss.mail.feature.folders.domain.leaves

/** The account's folders by id, with the path a server without `mailboxid` files into, and its `junk` folder. */
internal data class ArrivalTarget(
    val folderPaths: Map<String, String>,
    val junkFolderId: String?,
)

/** The Sieve for an account's arrival rules, the extensions it needs, and the rules it could not write. */
internal data class ArrivalSieve(
    val lines: List<String>,
    val extensions: List<String>,
    val unwritable: List<String>,
)

/**
 * Compiles [rules]' arrival rules in two passes, as Core decision 0021 describes:
 *
 * 1. Marks, flags, and labels, with `addflag`. Under RFC 5232 they change the flags that a later
 *    `fileinto` and the implicit `keep` store, so they apply wherever the mail lands.
 * 2. Every other action, in order. Copies and forwards (`:copy`, RFC 3894) go on; filing and Spam
 *    end with `stop`, so the first match wins and the rules after it do nothing more.
 *
 * A rule whose Sieve the server cannot run, for a missing extension or a pattern that is not
 * portable, is left out and listed in [ArrivalSieve.unwritable]; the caller refuses to save it.
 */
internal fun arrivalSieve(
    rules: List<MailRule>,
    target: ArrivalTarget,
    support: RuleSupport,
    zone: String,
): ArrivalSieve {
    val arrival = rules.filter { it.enabled && it.phase == RulePhase.Arrival }.sortedBy { it.order }
    val tests =
        arrival.associateWith { rule ->
            rule.condition.sieveTest(zone)?.takeIf { rule.runsOn(support, target) }
        }
    val written = arrival.filter { tests[it] != null }
    val lines =
        written.flatMap { rule -> block(tests.getValue(rule)!!, rule.flagCommands()) } +
            written.flatMap { rule ->
                block(tests.getValue(rule)!!, rule.copyCommands(target, support) + rule.filingCommands(target, support))
            }
    return ArrivalSieve(
        lines = lines,
        extensions =
            written
                .flatMap { it.extensions(support) }
                .toSet()
                .withFilingIds(support)
                .sorted(),
        unwritable = arrival.filter { tests[it] == null }.map { it.id },
    )
}

private fun block(
    test: String,
    commands: List<String>,
): List<String> = if (commands.isEmpty()) emptyList() else listOf("if $test {") + commands.map { "    $it;" } + "}"

private fun MailRule.flagCommands(): List<String> {
    val flags =
        actions.mapNotNull { action ->
            when (action) {
                RuleAction.MarkRead -> "\\Seen"
                RuleAction.Flag -> "\\Flagged"
                is RuleAction.Label -> action.keyword
                else -> null
            }
        } + listOfNotNull(marker.takeIf { phoneUsesMarker })
    return if (flags.isEmpty()) emptyList() else listOf("addflag ${sieveList(flags)}")
}

private fun MailRule.copyCommands(
    target: ArrivalTarget,
    support: RuleSupport,
): List<String> =
    actions.mapNotNull { action ->
        when (action) {
            is RuleAction.AlsoFile -> fileIntoCommand(action.folderId, target, support, copy = true)
            is RuleAction.Forward -> "redirect :copy ${sieveString(oneLine(action.address))}"
            else -> null
        }
    }

/** Spam wins over a folder when a rule has both, since it trains the server's filter. */
private fun MailRule.filingCommands(
    target: ArrivalTarget,
    support: RuleSupport,
): List<String> {
    val folder = actions.filterIsInstance<RuleAction.FileInto>().firstOrNull()?.folderId
    return when {
        RuleAction.Spam in actions -> {
            listOfNotNull("addflag \"\$junk\"", fileIntoCommand(target.junkFolderId, target, support), "stop")
        }

        folder != null -> {
            fileIntoCommand(folder, target, support)?.let { listOf(it, "stop") }.orEmpty()
        }

        else -> {
            emptyList()
        }
    }
}

/** Null for a folder the account no longer has, so the mail stays where it would have gone. */
private fun fileIntoCommand(
    folderId: String?,
    target: ArrivalTarget,
    support: RuleSupport,
    copy: Boolean = false,
): String? {
    val path = folderId?.let { target.folderPaths[it] } ?: return null
    val tag = if (copy) ":copy " else ""
    return if (support.filesById) {
        "fileinto $tag:mailboxid ${sieveString(folderId)} ${sieveString(path)}"
    } else {
        "fileinto $tag${sieveString(path)}"
    }
}

/** Whether the server has every extension the rule needs, and the Spam folder it files into. */
private fun MailRule.runsOn(
    support: RuleSupport,
    target: ArrivalTarget,
): Boolean =
    extensions(support).all { it in support.extensions || it.startsWith("comparator-") } &&
        (RuleAction.Spam !in actions || target.junkFolderId in target.folderPaths)

private fun MailRule.extensions(support: RuleSupport): Set<String> =
    condition.leaves.flatMap { it.sieveExtensions(support) }.toSet() +
        actions.flatMap { action ->
            when (action) {
                is RuleAction.FileInto -> listOf("fileinto")
                is RuleAction.AlsoFile -> listOf("fileinto", "copy")
                RuleAction.Spam -> listOf("fileinto", "imap4flags")
                RuleAction.MarkRead, RuleAction.Flag, is RuleAction.Label -> listOf("imap4flags")
                is RuleAction.Forward -> listOf("copy")
                else -> emptyList()
            }
        } +
        listOfNotNull("imap4flags".takeIf { phoneUsesMarker })

/** Filing by id needs `mailboxid`, and Stalwart refuses `:mailboxid` unless `mailbox` is declared too. */
private fun Set<String>.withFilingIds(support: RuleSupport): Set<String> =
    if ("fileinto" in this && support.filesById) {
        this + "mailboxid" + listOfNotNull("mailbox".takeIf { it in support.extensions })
    } else {
        this
    }
