package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.RulePattern
import com.otusfoss.mail.feature.folders.domain.SPACES
import com.otusfoss.mail.feature.folders.domain.foldCase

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
        SieveRegexWriter.write(if (ignoreCase) pattern.foldCase() else pattern)
    } catch (_: NotPortable) {
        null
    }

private object NotPortable : Exception() {
    private fun readResolve(): Any = NotPortable
}

private object SieveRegexWriter {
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

    /** A Sieve string cannot carry most control characters, so a pattern holding one is not portable. */
    private fun literal(char: Char): String =
        when {
            char < ' ' && char != '\t' -> throw NotPortable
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

    /**
     * `\s` becomes `[:space:]`, which POSIX and Rust both read as ASCII white space, since its line
     * break and other control characters cannot travel in a Sieve string.
     */
    private fun charSet(set: RulePattern.CharSet): String {
        val spaces = SPACE_CHARS.all { space -> set.ranges.any { space in it } }
        val ranges = merged(set.ranges).flatMap { it.withoutControls(spaces) }
        val plain = ranges.mapNotNull { it.withoutSpecialEnds() }
        val special = ranges.flatMap { it.specialEnds() }.distinct()
        if (set.negated && special.isNotEmpty()) throw NotPortable
        val prefix = if (set.negated) "^" else ""
        val classes = if (spaces) "[:space:]" else ""
        val bracket =
            (plain.joinToString("") { it.written() } + classes)
                .takeIf { it.isNotEmpty() }
                ?.let { "[$prefix$it]" }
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

/**
 * The range without control characters. White space ones are dropped when [spaces] writes them
 * as `[:space:]`; any other control character makes the pattern not portable.
 */
private fun CharRange.withoutControls(spaces: Boolean): List<CharRange> {
    val controls = filter { it < ' ' && it != '\t' }
    if (controls.any { !spaces || it !in SPACE_CONTROLS }) throw NotPortable
    return if (controls.isEmpty()) listOf(this) else filterNot { it in SPACE_CONTROLS }.map { it..it }.merge()
}

private fun List<CharRange>.merge(): List<CharRange> = merged(this)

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

private val SPACE_CONTROLS = '\n'..'\r'

/** The characters `\s` holds; a set with all of them is written with `[:space:]`. */
private val SPACE_CHARS = SPACES.flatMap { it.toList() }

private const val META = "\\.^$|?*+()[{"

/** Characters a class cannot hold the same way in POSIX and Rust syntax. */
private const val CLASS_SPECIAL = "]\\[^-&~"
