package com.otusfoss.mail.feature.folders.domain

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

/** A repeat bound above this would make the matcher's program too large. */
const val MAX_REPEAT = 100

private class PatternParser(
    source: String,
    private val names: Boolean,
) {
    private val text = PatternCursor(source)

    fun parse(): RulePattern = either().also { if (text.peek() != null) text.refuse(PatternProblem.Reason.Trailing) }

    private fun either(): RulePattern {
        val choices =
            buildList {
                add(sequence())
                while (text.skip('|')) add(sequence())
            }
        return choices.singleOrNull() ?: RulePattern.Either(choices)
    }

    private fun sequence(): RulePattern {
        val parts =
            buildList {
                while (text.peek() !in SEQUENCE_ENDS) add(repeated(atom()))
            }
        if (parts.isEmpty()) text.refuse(PatternProblem.Reason.Empty)
        return parts.singleOrNull() ?: RulePattern.Sequence(parts)
    }

    private fun repeated(atom: RulePattern): RulePattern {
        val (min, max) = quantifier() ?: return atom
        when (text.peek()) {
            '?', '+' -> text.refuse(PatternProblem.Reason.Unsupported)
            '*', '{' -> text.refuse(PatternProblem.Reason.BadRepeat)
        }
        if (atom is RulePattern.Start || atom is RulePattern.End) text.refuse(PatternProblem.Reason.BadRepeat)
        return RulePattern.Repeat(atom, min, max)
    }

    /** The least and most repeats of the quantifier here; null without one. */
    private fun quantifier(): Pair<Int, Int?>? =
        when {
            text.skip('*') -> 0 to null
            text.skip('+') -> 1 to null
            text.skip('?') -> 0 to 1
            text.peek() == '{' -> braces()
            else -> null
        }

    private fun braces(): Pair<Int, Int?> {
        val parts = text.until('}')?.split(',') ?: text.refuse(PatternProblem.Reason.BadRepeat)
        val min = bound(parts[0])
        val max = if (parts.size == 1) min else parts[1].takeIf { it.isNotEmpty() }?.let(::bound)
        val open = parts.size == 2 && parts[1].isEmpty()
        val valid = min != null && parts.size <= 2 && (open || (max != null && max >= min))
        if (!valid) text.refuse(PatternProblem.Reason.BadRepeat)
        if (min > MAX_REPEAT || (max ?: 0) > MAX_REPEAT) text.refuse(PatternProblem.Reason.TooLarge)
        text.skipPast('}')
        return min to if (open) null else max
    }

    /** Digits only, so signs such as `{-1}` are refused; too many digits count as too large. */
    private fun bound(digits: String): Int? =
        digits
            .takeIf { it.isNotEmpty() && it.all { char -> char in '0'..'9' } }
            ?.let { it.toIntOrNull() ?: text.refuse(PatternProblem.Reason.TooLarge) }

    private fun atom(): RulePattern =
        when (val char = text.next()) {
            '.' -> RulePattern.AnyChar
            '^' -> RulePattern.Start
            '$' -> RulePattern.End
            '[' -> PatternSetParser(text).parse()
            '(' -> group()
            '\\' -> text.escape(inSet = false)
            '*', '+', '?', '{' -> text.refuse(PatternProblem.Reason.BadRepeat, back = 1)
            else -> RulePattern.Literal(char)
        }

    private fun group(): RulePattern {
        val name = if (text.peek() == '?') groupName() else null
        val inner = either()
        if (!text.skip(')')) text.refuse(PatternProblem.Reason.Unbalanced)
        return RulePattern.Group(inner, name)
    }

    /** `(?<name>`: lookbehind, lookahead, and other `(?` forms are refused. */
    private fun groupName(): String {
        val name =
            text
                .until('>')
                ?.takeIf { names && it.startsWith('<') }
                ?.drop(1)
                ?.takeIf { it.isGroupName() }
                ?: text.refuse(PatternProblem.Reason.Unsupported)
        text.skipPast('>')
        return name
    }

    private companion object {
        val SEQUENCE_ENDS = setOf('|', ')', null)
    }
}

private fun String.isGroupName(): Boolean = firstOrNull()?.isLetter() == true && all { it.isLetterOrDigit() }
