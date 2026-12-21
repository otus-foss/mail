package com.otusfoss.mail.feature.folders.domain

internal class PatternRefused(
    val problem: PatternProblem,
) : Exception()

/** A pattern's text and how far it has been read. */
internal class PatternCursor(
    private val source: String,
) {
    private var at = 0

    /** The character [ahead] of the next one, without reading it; null past the end. */
    fun peek(ahead: Int = 0): Char? = source.getOrNull(at + ahead)

    /** Reads one character; at the end, something was left open. */
    fun next(): Char = peek()?.also { at++ } ?: refuse(PatternProblem.Reason.Unbalanced)

    /** Reads [char] when it is next, and says whether it was. */
    fun skip(char: Char): Boolean = (peek() == char).also { if (it) at++ }

    /** The text after the next character up to [end], without reading it; null when [end] is missing. */
    fun until(end: Char): String? = source.indexOf(end, at).takeIf { it > at }?.let { source.substring(at + 1, it) }

    fun skipPast(char: Char) {
        at = source.indexOf(char, at) + 1
    }

    /** What the characters after a backslash mean. */
    fun escape(inSet: Boolean): RulePattern =
        when (val char = next()) {
            'd' -> RulePattern.CharSet(DIGITS)
            's' -> RulePattern.CharSet(SPACES)
            'w' -> RulePattern.CharSet(WORD_CHARS)
            'D', 'S', 'W' -> if (inSet) refuse(PatternProblem.Reason.Unsupported) else negatedClass(char)
            't' -> RulePattern.Literal('\t')
            'n' -> RulePattern.Literal('\n')
            in ESCAPABLE -> RulePattern.Literal(char)
            else -> refuse(PatternProblem.Reason.Unsupported, back = 2)
        }

    private fun negatedClass(char: Char): RulePattern =
        when (char) {
            'D' -> RulePattern.CharSet(DIGITS, negated = true)
            'S' -> RulePattern.CharSet(SPACES, negated = true)
            else -> RulePattern.CharSet(WORD_CHARS, negated = true)
        }

    /** Refuses the pattern at the next character, or [back] characters before it. */
    fun refuse(
        reason: PatternProblem.Reason,
        back: Int = 0,
    ): Nothing = throw PatternRefused(PatternProblem(reason, at - back))
}

private const val ESCAPABLE = "\\.^$|?*+()[]{}-/"
