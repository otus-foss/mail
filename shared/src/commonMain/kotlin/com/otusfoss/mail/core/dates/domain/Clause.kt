package com.otusfoss.mail.core.dates.domain

/** Whether a term follows the phrase at [cue], which makes it a rule and not a date: "due within 14 days". */
internal fun DateLine.statesTerm(cue: IntRange): Boolean = TERM_AFTER.matchesAt(folded, cue.last + 1)

/**
 * Whether the phrase at [cue], after [date], stands in the date's own clause: no comma, colon, "and"
 * or "or" between them, no term, and at most five words. "On 3 February, your plan renews" keeps its
 * comma, which only closes the date's opening words.
 */
internal fun DateLine.sameClause(
    date: WrittenDate,
    cue: IntRange,
): Boolean {
    val from = date.range.last + 1
    if (cue.first !in from..from + LONGEST_BACK) return false
    val between = folded.substring(from, cue.first)
    val words = if (opensSentence(date)) between.removePrefix(",") else between
    return !CLAUSE_BREAK.containsMatchIn(words) &&
        !TERM.containsMatchIn(words) &&
        words.split(' ').count { it.isNotEmpty() } <= MOST_WORDS_BACK &&
        sentence(date.range).last >= cue.last
}

private fun DateLine.opensSentence(date: WrittenDate): Boolean =
    folded.substring(sentence(date.range).first, date.range.first).trim() in OPENINGS

private const val MOST_WORDS_BACK = 5
private const val LONGEST_BACK = 100
private val OPENINGS = setOf("on", "le", "il")

/** A comma between two digits is a price's. */
private val CLAUSE_BREAK = Regex("""[:;]|,(?!\d\d)|(?<![\p{L}])(?:and|or|und|oder|et|e|ou|o)(?![\p{L}])""")

private const val UNIT =
    "(?:days?|weeks?|months?|tagen?|wochen?|monaten?|jours?|semaines?|mois|giorni|mesi|settimane|gg)"
private const val TERM_WORD =
    "(?:within|innert|innerhalb|binnen|upon receipt|on receipt|after receipt|immediately|sofort|nach erhalt|" +
        "a reception|al ricevimento|a vista)"
private const val TERM_SPAN =
    """(?:(?:(?:in|sous|entro|dans|tra|fra|nach|after|net|netto) )?(?:(?:les|i|der|den) )?\d{1,3}[ -]?$UNIT""" +
        """|net \d{1,3}(?![\d.,/]))"""

internal const val TERM_PATTERN = """(?<![\p{L}\p{N}])(?:$TERM_WORD|$TERM_SPAN)(?![\p{L}])"""

private val TERM = Regex(TERM_PATTERN)
private val TERM_AFTER =
    Regex(
        """(?: ?[:-])?(?: (?:is|be|are|ist|sind|est|netto|net|payable|zahlbar))?[ :-]*""" +
            """(?:$TERM_WORD|$TERM_SPAN)(?![\p{L}])""",
    )
