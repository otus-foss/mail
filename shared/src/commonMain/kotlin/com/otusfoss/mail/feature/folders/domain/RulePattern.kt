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

/** Why a pattern is refused, and at which character. */
data class PatternProblem(
    val reason: Reason,
    val position: Int,
) {
    enum class Reason { Empty, Unsupported, Unbalanced, BadRange, BadRepeat, TooLarge, Trailing }
}

/** The pattern, or why it is refused. */
sealed interface ParsedPattern {
    data class Valid(
        val pattern: RulePattern,
    ) : ParsedPattern

    data class Invalid(
        val problem: PatternProblem,
    ) : ParsedPattern
}

/** Parses [source]. [names] allows `(?<name>...)` groups, which only extract patterns use. */
fun parseRulePattern(
    source: String,
    names: Boolean = false,
): ParsedPattern =
    try {
        PatternParser(source, names)
            .parse()
            .let { pattern ->
                if (pattern.programSize > MAX_PROGRAM) {
                    ParsedPattern.Invalid(PatternProblem(PatternProblem.Reason.TooLarge, 0))
                } else {
                    ParsedPattern.Valid(pattern)
                }
            }
    } catch (refused: PatternRefused) {
        ParsedPattern.Invalid(refused.problem)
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

/** A repeat bound above this would make the matcher's program too large. */
const val MAX_REPEAT = 100

internal val DIGITS = listOf('0'..'9')
internal val SPACES = listOf(' '..' ', '\t'..'\r')
internal val WORD_CHARS = listOf('a'..'z', 'A'..'Z', '0'..'9', '_'..'_')

private class PatternRefused(
    val problem: PatternProblem,
) : Exception()

private class PatternParser(
    private val source: String,
    private val names: Boolean,
) {
    private var at = 0

    fun parse(): RulePattern = either().also { if (at < source.length) refuse(PatternProblem.Reason.Trailing) }

    private fun either(): RulePattern {
        val choices =
            buildList {
                add(sequence())
                while (peek() == '|') {
                    at++
                    add(sequence())
                }
            }
        return choices.singleOrNull() ?: RulePattern.Either(choices)
    }

    private fun sequence(): RulePattern {
        val parts =
            buildList {
                while (at < source.length && peek() != '|' && peek() != ')') add(repeated(atom()))
            }
        if (parts.isEmpty()) refuse(PatternProblem.Reason.Empty)
        return parts.singleOrNull() ?: RulePattern.Sequence(parts)
    }

    private fun repeated(atom: RulePattern): RulePattern {
        val bounds =
            when (peek()) {
                '*' -> (0 to null).also { at++ }
                '+' -> (1 to null).also { at++ }
                '?' -> (0 to 1).also { at++ }
                '{' -> braces()
                else -> return atom
            }
        if (peek() == '?' || peek() == '+') refuse(PatternProblem.Reason.Unsupported)
        if (peek() == '*' || peek() == '{') refuse(PatternProblem.Reason.BadRepeat)
        if (atom is RulePattern.Start || atom is RulePattern.End) refuse(PatternProblem.Reason.BadRepeat)
        return RulePattern.Repeat(atom, bounds.first, bounds.second)
    }

    private fun braces(): Pair<Int, Int?> {
        val close = source.indexOf('}', at).takeIf { it > at } ?: refuse(PatternProblem.Reason.BadRepeat)
        val parts = source.substring(at + 1, close).split(',')
        val min = parts[0].bound()
        val max = if (parts.size == 1) min else parts[1].takeIf { it.isNotEmpty() }?.bound()
        val open = parts.size == 2 && parts[1].isEmpty()
        val valid = min != null && parts.size <= 2 && (open || (max != null && max >= min))
        if (!valid) refuse(PatternProblem.Reason.BadRepeat)
        if (min > MAX_REPEAT || (max ?: 0) > MAX_REPEAT) refuse(PatternProblem.Reason.TooLarge)
        at = close + 1
        return min to if (open) null else max
    }

    /** Digits only, so signs such as `{-1}` are refused; too many digits count as too large. */
    private fun String.bound(): Int? =
        takeIf { it.isNotEmpty() && it.all { char -> char in '0'..'9' } }
            ?.let { it.toIntOrNull() ?: refuse(PatternProblem.Reason.TooLarge) }

    private fun atom(): RulePattern =
        when (val char = source[at++]) {
            '.' -> RulePattern.AnyChar
            '^' -> RulePattern.Start
            '$' -> RulePattern.End
            '[' -> charSet()
            '(' -> group()
            '\\' -> escape(inSet = false)
            '*', '+', '?', '{' -> refuse(PatternProblem.Reason.BadRepeat, at - 1)
            else -> RulePattern.Literal(char)
        }

    private fun group(): RulePattern {
        val name = if (source.startsWith("?", at)) groupName() else null
        val inner = either()
        if (peek() != ')') refuse(PatternProblem.Reason.Unbalanced)
        at++
        return RulePattern.Group(inner, name)
    }

    /** `(?<name>`: lookbehind, lookahead, and other `(?` forms are refused. */
    private fun groupName(): String {
        val end = source.indexOf('>', at)
        val name = if (source.startsWith("?<", at) && end > at + 2) source.substring(at + 2, end) else null
        if (!names || name == null || !name.all { it.isLetterOrDigit() } || !name[0].isLetter()) {
            refuse(PatternProblem.Reason.Unsupported)
        }
        at = end + 1
        return name
    }

    private fun charSet(): RulePattern {
        val negated = peek() == '^'
        if (negated) at++
        val ranges =
            buildList {
                while (peek() != ']') {
                    if (at >= source.length) refuse(PatternProblem.Reason.Unbalanced)
                    addAll(setItem())
                }
            }
        at++
        if (ranges.isEmpty()) refuse(PatternProblem.Reason.BadRange)
        return RulePattern.CharSet(ranges, negated)
    }

    private fun setItem(): List<CharRange> {
        val first = setChar() ?: return setClass()
        if (peek() != '-' || source.getOrNull(at + 1) == ']') return listOf(first..first)
        at++
        val last = setChar() ?: refuse(PatternProblem.Reason.BadRange)
        if (last < first) refuse(PatternProblem.Reason.BadRange)
        return listOf(first..last)
    }

    /** `\d`, `\s`, or `\w` in a set. A range from or to a class, such as `[\d-z]`, is refused. */
    private fun setClass(): List<CharRange> {
        val ranges = (escape(inSet = true) as RulePattern.CharSet).ranges
        if (peek() == '-' && source.getOrNull(at + 1) != ']') refuse(PatternProblem.Reason.BadRange)
        return ranges
    }

    /** The next plain or escaped character in a set; null for a class such as `\d`. */
    private fun setChar(): Char? {
        val char = source.getOrNull(at) ?: refuse(PatternProblem.Reason.Unbalanced)
        if (char == '[') refuse(PatternProblem.Reason.Unsupported)
        if (char != '\\') return char.also { at++ }
        val next = source.getOrNull(at + 1) ?: refuse(PatternProblem.Reason.Unbalanced)
        at++
        if (next in "dsw") return null
        return (escape(inSet = true) as RulePattern.Literal).char
    }

    private fun escape(inSet: Boolean): RulePattern {
        val char = source.getOrNull(at++) ?: refuse(PatternProblem.Reason.Unbalanced)
        return when (char) {
            'd' -> RulePattern.CharSet(DIGITS)
            's' -> RulePattern.CharSet(SPACES)
            'w' -> RulePattern.CharSet(WORD_CHARS)
            'D', 'S', 'W' -> if (inSet) refuse(PatternProblem.Reason.Unsupported) else negatedClass(char)
            't' -> RulePattern.Literal('\t')
            'n' -> RulePattern.Literal('\n')
            in ESCAPABLE -> RulePattern.Literal(char)
            else -> refuse(PatternProblem.Reason.Unsupported, at - 2)
        }
    }

    private fun negatedClass(char: Char): RulePattern =
        when (char) {
            'D' -> RulePattern.CharSet(DIGITS, negated = true)
            'S' -> RulePattern.CharSet(SPACES, negated = true)
            else -> RulePattern.CharSet(WORD_CHARS, negated = true)
        }

    private fun peek(): Char? = source.getOrNull(at)

    private fun refuse(
        reason: PatternProblem.Reason,
        position: Int = at,
    ): Nothing = throw PatternRefused(PatternProblem(reason, position))
}

private const val ESCAPABLE = "\\.^$|?*+()[]{}-/"
