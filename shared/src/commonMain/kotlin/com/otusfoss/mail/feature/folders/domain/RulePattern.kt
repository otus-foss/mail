package com.otusfoss.mail.feature.folders.domain

/**
 * A rule's regular expression, parsed into the portable subset of Core decision 0021: literals,
 * `.`, bracket classes, `\d`, `\s`, `\w`, `*`, `+`, `?`, `{n,m}`, alternation, groups, `^`, and
 * `$`. Sieve, the phone's matcher, and the editor all start from this tree, so a pattern means the
 * same thing everywhere. Named groups are only for extract patterns.
 */
sealed interface RulePattern {
    data class Literal(
        val char: Char,
    ) : RulePattern

    /** Any character but a line break. */
    data object AnyChar : RulePattern

    data class CharSet(
        val ranges: List<CharRange>,
        val negated: Boolean = false,
    ) : RulePattern

    data object Start : RulePattern

    data object End : RulePattern

    data class Sequence(
        val parts: List<RulePattern>,
    ) : RulePattern

    data class Either(
        val choices: List<RulePattern>,
    ) : RulePattern

    /** [max] is null for no upper bound. */
    data class Repeat(
        val pattern: RulePattern,
        val min: Int,
        val max: Int?,
    ) : RulePattern

    data class Group(
        val pattern: RulePattern,
        val name: String? = null,
    ) : RulePattern
}

/**
 * The pattern with both cases of every ASCII letter, so `fail` matches `FAIL` and `[^a]` refuses
 * `A` too. Folding happens before matching and before writing Sieve, so both read it alike.
 */
fun RulePattern.foldCase(): RulePattern =
    when (this) {
        is RulePattern.Literal -> {
            if (char.isAsciiLetter()) {
                RulePattern.CharSet(
                    listOf(char..char).withOtherCase(),
                )
            } else {
                this
            }
        }

        is RulePattern.CharSet -> {
            copy(ranges = ranges.withOtherCase())
        }

        is RulePattern.Sequence -> {
            RulePattern.Sequence(parts.map { it.foldCase() })
        }

        is RulePattern.Either -> {
            RulePattern.Either(choices.map { it.foldCase() })
        }

        is RulePattern.Repeat -> {
            copy(pattern = pattern.foldCase())
        }

        is RulePattern.Group -> {
            copy(pattern = pattern.foldCase())
        }

        else -> {
            this
        }
    }

/** The ranges plus the other case of the ASCII letters in them. */
private fun List<CharRange>.withOtherCase(): List<CharRange> =
    this +
        flatMap { range ->
            listOf('a'..'z', 'A'..'Z').mapNotNull { letters ->
                val first = maxOf(range.first, letters.first)
                val last = minOf(range.last, letters.last)
                if (first > last) null else first.swapCase()..last.swapCase()
            }
        }

private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

private fun Char.swapCase(): Char = if (this in 'a'..'z') uppercaseChar() else lowercaseChar()

internal val DIGITS = listOf('0'..'9')
internal val SPACES = listOf(' '..' ', '\t'..'\r')
internal val WORD_CHARS = listOf('a'..'z', 'A'..'Z', '0'..'9', '_'..'_')
