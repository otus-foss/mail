package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.RulePattern

/**
 * Writes [pattern] for the Sieve `regex` extension so that POSIX extended regex servers and
 * Stalwart, whose `fancy-regex` crate follows Rust's syntax, read it the same way. Null when the
 * pattern has a negated set holding a character the two syntaxes treat differently in a class.
 *
 * - `\d`, `\s`, and `\w` become ASCII ranges, since POSIX has no shorthand classes and Rust's
 *   match Unicode.
 * - Stalwart ignores the comparator for `:regex`, so [ignoreCase] spells out both cases, `[aA]`,
 *   instead of relying on `i;ascii-casemap`.
 * - Inside a class, POSIX reads a backslash literally and Rust as an escape, and Rust also reads
 *   `[`, `&&`, `--`, and `~~` as set operations. Those characters move out of the class into an
 *   alternation.
 */
internal fun sieveRegex(
    pattern: RulePattern,
    ignoreCase: Boolean,
): String? =
    try {
        SieveRegexWriter(ignoreCase).write(pattern)
    } catch (_: NotPortable) {
        null
    }

private object NotPortable : Exception() {
    private fun readResolve(): Any = NotPortable
}

private class SieveRegexWriter(
    private val ignoreCase: Boolean,
) {
    fun write(pattern: RulePattern): String =
        when (pattern) {
            is RulePattern.Literal -> literal(pattern.char)
            RulePattern.AnyChar -> "."
            is RulePattern.CharSet -> charSet(pattern)
            RulePattern.Start -> "^"
            RulePattern.End -> "$"
            is RulePattern.Sequence -> pattern.parts.joinToString("") { write(it) }
            is RulePattern.Either -> pattern.choices.joinToString("|", "(", ")") { write(it) }
            is RulePattern.Group -> "(${write(pattern.pattern)})"
            is RulePattern.Repeat -> repeated(pattern)
        }

    private fun literal(char: Char): String =
        when {
            ignoreCase && char.isAsciiLetter() -> "[${char.lowercaseChar()}${char.uppercaseChar()}]"
            char in META -> "\\$char"
            else -> char.toString()
        }

    private fun repeated(repeat: RulePattern.Repeat): String {
        val inner = write(repeat.pattern)
        val atom =
            when (repeat.pattern) {
                is RulePattern.Sequence, is RulePattern.Repeat -> "($inner)"
                else -> inner
            }
        val quantifier =
            when {
                repeat.min == 0 && repeat.max == null -> "*"
                repeat.min == 1 && repeat.max == null -> "+"
                repeat.min == 0 && repeat.max == 1 -> "?"
                repeat.max == null -> "{${repeat.min},}"
                repeat.max == repeat.min -> "{${repeat.min}}"
                else -> "{${repeat.min},${repeat.max}}"
            }
        return atom + quantifier
    }

    private fun charSet(set: RulePattern.CharSet): String {
        val ranges = merged(if (ignoreCase) set.ranges.flatMap { it.withOtherCase() } else set.ranges)
        val plain = ranges.mapNotNull { it.withoutSpecialEnds() }
        val special = ranges.flatMap { it.specialEnds() }.distinct()
        if (set.negated && special.isNotEmpty()) throw NotPortable
        val prefix = if (set.negated) "^" else ""
        val bracket = plain.takeIf { it.isNotEmpty() }?.joinToString("", "[$prefix", "]") { it.written() }
        val choices = listOfNotNull(bracket) + special.map { literal(it) }
        return choices.singleOrNull() ?: choices.joinToString("|", "(", ")")
    }

    private fun CharRange.written(): String = if (first == last) "$first" else "$first-$last"
}

/** The range without the [CLASS_SPECIAL] characters at its ends; null when nothing is left. */
private fun CharRange.withoutSpecialEnds(): CharRange? {
    val start = firstOrNull { it !in CLASS_SPECIAL } ?: return null
    return start..reversed().first { it !in CLASS_SPECIAL }
}

/** The [CLASS_SPECIAL] characters at the range's ends, which a class cannot hold. */
private fun CharRange.specialEnds(): List<Char> =
    takeWhile { it in CLASS_SPECIAL } + reversed().takeWhile { it in CLASS_SPECIAL }

/** Sorted ranges with overlapping and touching ones joined. */
private fun merged(ranges: List<CharRange>): List<CharRange> =
    ranges
        .sortedBy { it.first }
        .fold(emptyList()) { joined, range ->
            val last = joined.lastOrNull()
            if (last != null && range.first <= last.last + 1) {
                joined.dropLast(1) + listOf(last.first..maxOf(last.last, range.last))
            } else {
                joined + listOf(range)
            }
        }

/** The range plus the other case of the ASCII letters in it. */
private fun CharRange.withOtherCase(): List<CharRange> =
    listOf(this) +
        listOf('a'..'z', 'A'..'Z')
            .mapNotNull { letters ->
                val first = maxOf(first, letters.first)
                val last = minOf(last, letters.last)
                if (first > last) null else first.swapCase()..last.swapCase()
            }

private fun Char.swapCase(): Char = if (isLowerCase()) uppercaseChar() else lowercaseChar()

private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

private const val META = "\\.^$|?*+()[{"

/** Characters a class cannot hold the same way in POSIX and Rust syntax. */
private const val CLASS_SPECIAL = "]\\[^-&~"
