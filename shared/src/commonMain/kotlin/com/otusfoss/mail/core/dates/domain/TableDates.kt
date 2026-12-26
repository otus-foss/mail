package com.otusfoss.mail.core.dates.domain

/**
 * Whether the label at [range] is a table's cell: it opens its line, its date follows directly, and
 * the line holds nothing else than the date, a time and a word or two in brackets.
 */
internal fun DateLine.isCell(range: IntRange): Boolean {
    val date = dates.firstOrNull { it.range.first > range.last } ?: return false
    val linked = LINK.replaceFirst(folded.substring(range.last + 1, date.range.first), "")
    return folded.substring(0, range.first).all { it in BETWEEN_CELLS } &&
        linked.all { it in BETWEEN_CELLS } &&
        endsRow(date)
}

private fun DateLine.endsRow(date: WrittenDate): Boolean {
    val end = timeAfter(date.range.last)?.end ?: (date.range.last + 1)
    return ROW_END.matches(folded.substring(end))
}

private const val BETWEEN_CELLS = " *-•|>·"

/** "Hinfahrt am", "Départ le". */
private val LINK = Regex("""^ (?:am|on|le|il)(?= )""")
private val ROW_END = Regex("""[ |.)]{0,4}(?:\([^()]{1,25}\))?[ |.]{0,4}""")
internal val OTHER_SUBJECT =
    Regex(
        """(?<![\p{L}])(?:order|invoice|delivery|parcel|bestellung|\p{L}{0,20}rechnung|lieferung|""" +
            """commande|facture|livraison|ordine|fattura|consegna|konto|account|survey|feedback|system|""" +
            """maintenance|wartung)""",
    )
