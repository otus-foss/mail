package com.otusfoss.mail.feature.folders.domain

/** Reads a set such as `[a-z\d]` from [text], after its opening bracket. */
internal class PatternSetParser(
    private val text: PatternCursor,
) {
    fun parse(): RulePattern {
        val negated = text.skip('^')
        val ranges =
            buildList {
                while (!text.skip(']')) addAll(item())
            }
        if (ranges.isEmpty()) text.refuse(PatternProblem.Reason.BadRange)
        return RulePattern.CharSet(ranges, negated)
    }

    private fun item(): List<CharRange> {
        val first = char() ?: return shorthand()
        return listOf(first..(if (startsRange()) rangeEnd(first) else first))
    }

    /** Whether a `-` here joins two characters, rather than being the last one of the set. */
    private fun startsRange(): Boolean = text.peek() == '-' && text.peek(1) != ']'

    private fun rangeEnd(first: Char): Char {
        text.skip('-')
        val last = char()
        if (last == null || last < first) text.refuse(PatternProblem.Reason.BadRange)
        return last
    }

    /** `\d`, `\s`, or `\w` in a set. A range from or to a class, such as `[\d-z]`, is refused. */
    private fun shorthand(): List<CharRange> {
        val ranges = (text.escape(inSet = true) as RulePattern.CharSet).ranges
        if (startsRange()) text.refuse(PatternProblem.Reason.BadRange)
        return ranges
    }

    /** The next plain or escaped character; null, with its backslash read, for a class such as `\d`. */
    private fun char(): Char? =
        when (text.peek()) {
            '[' -> text.refuse(PatternProblem.Reason.Unsupported)
            '\\' -> escapedChar()
            else -> text.next()
        }

    private fun escapedChar(): Char? {
        text.skip('\\')
        val shorthand = text.peek()?.let { it in SHORTHANDS } ?: text.refuse(PatternProblem.Reason.Unbalanced, back = 1)
        return if (shorthand) null else (text.escape(inSet = true) as RulePattern.Literal).char
    }

    private companion object {
        const val SHORTHANDS = "dsw"
    }
}
