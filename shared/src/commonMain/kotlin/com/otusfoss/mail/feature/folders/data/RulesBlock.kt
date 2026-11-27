package com.otusfoss.mail.feature.folders.data

import com.otusfoss.core.storage.storedName

/**
 * The v3 rules block: the rules on one JSON line, then the Sieve [arrivalSieve] wrote for them.
 * The JSON holds a SHA-256 hash of that Sieve, so reading back compares the hash instead of
 * regenerating the Sieve; a reader can then detect hand edits even in a block with rules it does
 * not understand. See Core decision 0021.
 */
internal fun encodeRulesBlock(
    rules: StoredRules,
    sieve: List<String>,
): String =
    buildList {
        add(BLOCK_BEGIN)
        add(NOTE)
        add(RULES_PREFIX + rules.copy(sieveHash = sieveHash(sieve)).toJsonLine())
        addAll(sieve)
        add(BLOCK_END)
    }.joinToString(CRLF, postfix = CRLF)

/** The rules in a v3 block and whether its Sieve was edited elsewhere; null without a readable v3 line. */
internal fun decodeRulesBlock(text: String): ReadRules? {
    val lines = text.lineSequence().map { it.trimEnd('\r') }.toList()
    val rules = lines.firstOrNull { it.startsWith(RULES_PREFIX) }?.removePrefix(RULES_PREFIX)?.let(::parseRulesJson)
    val sieve = lines.filterNot { it in BLOCK_LINES || it.startsWith(RULES_PREFIX) || it.startsWith("$REQUIRE ") }
    return rules?.let { ReadRules(it, changedElsewhere = it.sieveHash != sieveHash(sieve)) }
}

internal data class ReadRules(
    val rules: StoredRules,
    val changedElsewhere: Boolean,
)

/**
 * The hash input is the Sieve lines without line ends, trailing spaces, or blank lines, joined
 * with LF, since servers may store other line ends and trailing spaces; neither is an edit.
 */
private fun sieveHash(sieve: List<String>): String =
    storedName(
        sieve
            .map { it.trimEnd() }
            .filter { it.isNotEmpty() }
            .joinToString("\n"),
    )

internal const val RULES_PREFIX = "# otus-rules-v3 "

private val BLOCK_LINES = setOf(BLOCK_BEGIN, NOTE, BLOCK_END)
