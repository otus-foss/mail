package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.RuleSupport

/** The rules Otus keeps in its block, by folder, and the UTC offset its day and time conditions use. */
internal data class RuleBlock(
    val folders: List<BlockFolder>,
    val zone: String = UTC,
)

/**
 * The rules read from a block. [changedElsewhere] when its Sieve no longer matches its JSON line.
 * [newer] when a newer Otus Mail wrote it in a format this version cannot read; it must not be
 * replaced, since this version would drop every rule it does not understand.
 */
internal data class ReadBlock(
    val block: RuleBlock,
    val changedElsewhere: Boolean,
    val newer: Boolean = false,
)

internal const val BLOCK_BEGIN = "# BEGIN otus-rules"
internal const val BLOCK_END = "# END otus-rules"
internal const val NOTE = "# Otus Mail writes this block. Change these rules in Otus Mail; edits here are replaced."
private const val BLOCK_VERSION = 2L

/** The newest block this version reads; v3 blocks go to [decodeRulesBlock] before this reader sees them. */
private const val LATEST_VERSION = 3L
private const val METADATA_PREFIX = "# otus-rules-v$BLOCK_VERSION "
private val VERSION_LINE = Regex("""^# otus-rules-v(\d+) """)
internal const val CRLF = "\r\n"

/**
 * The `require` line a block held before it moved above the block. Only a line with nothing else
 * on it, so a command added behind it still counts as an edit.
 */
private val REQUIRE_INSIDE = Regex("""require \["[^"\\]*"(, "[^"\\]*")*];""")

/** Ends the `require` line the app writes, so it can find that line again. */
internal const val REQUIRE_MARK = "# otus-rules"

/**
 * The whole block, from [BLOCK_BEGIN] to [BLOCK_END] with CRLF line ends. The JSON line before the
 * Sieve lets the app read the rules back. The extensions it uses are in [encodeRequire], since a
 * `require` must come before every other command.
 */
internal fun encodeBlock(
    block: RuleBlock,
    support: RuleSupport,
): String =
    buildList {
        add(BLOCK_BEGIN)
        add(NOTE)
        add(METADATA_PREFIX + blockJson(block))
        addAll(sieveLines(block.folders, support, block.zone))
        add(BLOCK_END)
    }.joinToString(CRLF, postfix = CRLF)

/** The `require` line, with its CRLF, for the extensions [block] uses; null when it uses none. */
internal fun encodeRequire(
    block: RuleBlock,
    support: RuleSupport,
): String? = requireLine(blockExtensions(block.folders, support))

/**
 * Reads the rules from a block's text. The Sieve is regenerated from its JSON and compared, so an
 * edit made in another app is reported instead of being silently replaced. A block without a
 * readable JSON line yields no rules and counts as changed elsewhere, and so does one whose rules
 * hold text Otus does not write ([UnwritableRuleText]): its Sieve cannot be regenerated, and the
 * server may run something else than the rules show. A block written before the `require` moved
 * out of it still holds one; that line is left out of the comparison. A block a newer version wrote
 * yields no rules and is marked [ReadBlock.newer].
 */
internal fun decodeBlock(
    text: String,
    support: RuleSupport,
): ReadBlock {
    val block =
        text
            .lineSequence()
            .map { it.trimEnd('\r') }
            .firstOrNull { it.startsWith(METADATA_PREFIX) }
            ?.let { parseBlockJson(it.removePrefix(METADATA_PREFIX)) }
    return when {
        blockVersion(text) > LATEST_VERSION -> ReadBlock(NO_RULES, changedElsewhere = false, newer = true)
        block == null -> ReadBlock(NO_RULES, changedElsewhere = true)
        else -> ReadBlock(block, changedElsewhere = !block.isWrittenAs(text, support))
    }
}

/** Whether writing this block gives [text]; false when it holds text that is never written. */
private fun RuleBlock.isWrittenAs(
    text: String,
    support: RuleSupport,
): Boolean =
    try {
        normalized(encodeBlock(this, support)) == normalized(text)
    } catch (expected: UnwritableRuleText) {
        false
    }

private val NO_RULES = RuleBlock(emptyList())

/** The version on the block's JSON line; 0 without one. A number too long to read counts as newer. */
private fun blockVersion(text: String): Long =
    text
        .lineSequence()
        .firstNotNullOfOrNull { VERSION_LINE.find(it.trimEnd('\r')) }
        ?.let { it.groupValues[1].toLongOrNull() ?: Long.MAX_VALUE }
        ?: 0L

/** Servers may store other line ends or trailing spaces; neither is an edit. */
private fun normalized(text: String): String =
    text
        .lines()
        .map { it.trimEnd() }
        .filterNot { it.matches(REQUIRE_INSIDE) }
        .joinToString("\n")
        .trimEnd()

/** Where the block sits in a script: [start] is its first character, [end] the one after its last line end. */
internal data class BlockSpan(
    val start: Int,
    val end: Int,
)

/** The block in [script], from its begin line to the end of its end line; null when there is none. */
internal fun findBlock(script: String): BlockSpan? {
    val start = lineStarts(script).firstOrNull { script.lineAt(it) == BLOCK_BEGIN }
    val endLine =
        start?.let { begin -> lineStarts(script).firstOrNull { it > begin && script.lineAt(it) == BLOCK_END } }
    val newline = endLine?.let { script.indexOf('\n', it) }
    return when {
        start == null || newline == null -> null
        newline < 0 -> BlockSpan(start, script.length)
        else -> BlockSpan(start, newline + 1)
    }
}

/** The text of the block in [script], or null. */
internal fun blockText(script: String): String? = findBlock(script)?.let { script.substring(it.start, it.end) }

internal fun lineStarts(text: String): Sequence<Int> =
    generateSequence(0) { start ->
        text
            .indexOf('\n', start)
            .takeIf { it >= 0 }
            ?.plus(1)
            ?.takeIf { it < text.length }
    }

internal fun String.lineAt(start: Int): String {
    val end = indexOf('\n', start).let { if (it < 0) length else it }
    return substring(start, end).trimEnd('\r', ' ', '\t')
}
