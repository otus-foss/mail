package com.otusfoss.mail.core.codes.domain

/** The runs of letters and digits on [line], with single dashes inside: "482913", "G-482913", "DJZ-TLX". */
internal fun tokens(line: String): List<MatchResult> = TOKEN.findAll(line).filterNot { continues(it, line) }.toList()

/** Whether [token] is the rest of a dashed run that [TOKEN] cut off, as in "…-1a|-1a-1a". */
private fun continues(
    token: MatchResult,
    line: String,
): Boolean {
    val start = token.range.first
    return start >= 2 && line[start - 1] == '-' && line[start - 2].isTokenChar()
}

private fun Char.isTokenChar(): Boolean = this in 'A'..'Z' || this in 'a'..'z' || this in '0'..'9'

/**
 * A regex engine may recurse once per dashed group, so a line of thousands of them would overflow
 * its stack; the match stops after [MOST_GROUPS], and [continues] drops what is left of such a run,
 * which is no code anyway.
 */
private val TOKEN = Regex("""[A-Za-z0-9]+(?:-[A-Za-z0-9]+){0,$MOST_GROUPS}""")
private const val MOST_GROUPS = 16
