package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/*
 * What a table's status cell, or a "Status:" item, says of its bill or booking: that nothing is left
 * of it, or that it is still open. It speaks of its own row and no other.
 */

/** The heading of a column of statuses, as a whole cell. */
internal val STATUS_HEADING = Regex("""(?:payment |zahlungs)?status|state|stand|statut|stato""")

/** Whether this row of a table is settled, by the cell at [status] or by a cell that is one such word. */
internal fun DateLine.isSettledRow(status: Int = -1): Boolean =
    if (cells.size > 1) {
        cells.getOrNull(status)?.let { folded.substring(it).saysSettled() } == true ||
            cells.any { SETTLED_CELL.matches(folded.substring(it)) }
    } else {
        folded.saysSettled(SETTLED_IN_ROW)
    }

/**
 * A mail that lists one item as settled and another as open is still about the open one, so the
 * lines of the settled ones are not read at all.
 */
internal fun List<List<DateLine>>.withoutSettledItems(): List<List<DateLine>> {
    val said = flatten().distinct().flatMap { it.statuses() }
    if (said.none { OPEN.containsMatchIn(it) } || said.none { it.saysSettled() }) return this
    return map { lines ->
        lines.filterNot { line -> line.statuses().let { it.isNotEmpty() && it.all(String::saysSettled) } }
    }
}

/** What follows each "Status:" on this line. */
private fun DateLine.statuses(): List<String> = STATUS_ITEM.findAll(folded).map { it.groupValues[1] }.toList()

private fun String.saysSettled(words: Regex = SETTLED): Boolean =
    words.containsMatchIn(this) && !OPEN.containsMatchIn(this)

private val PAID_OR_CALLED_OFF =
    listOf("paid", "settled", "refunded", "credited", "cancell?ed", "bezahlt", "beglichen", "storniert", "erledigt") +
        listOf("payée?", "réglée?", "annulée?", "remboursée?", "pagat[oa]", "saldat[oa]", "annullat[oa]")

/** "Complete" alone says it of a status, and asks for something anywhere else in a row. */
private val DONE = PAID_OR_CALLED_OFF + listOf("complete", "completed")

private val SETTLED = wholeWords(DONE)
private val SETTLED_CELL = Regex(wholeWords(DONE).pattern + """[.!]?""")
private val SETTLED_IN_ROW = Regex(wholeWords(PAID_OR_CALLED_OFF).pattern + """|(?<![\p{L}])completed?[ .]*$""")

/** Words that leave a row open, a negation among them: "Not paid", "nicht bezahlt", "non réglée". */
private val OPEN =
    wholeWords(
        listOf("not", "open", "unpaid", "outstanding", "pending", "overdue", "due", "partially", "partly") +
            listOf("nicht", "offene?", "unbezahlt", "ausstehend", "überfällig", "teilweise", "fällig") +
            listOf("non", "pas", "ouverte?", "en attente", "impayée?", "partiellement") +
            listOf("apert[oa]", "da pagare", "in sospeso", "scadut[oa]", "parzialmente"),
    )

private val STATUS_ITEM =
    Regex(
        """(?<![\p{L}])(?:payment status|zahlungsstatus|status|statut|stato)""" +
            """(?: (?:del |du )?(?:payment|pagamento|paiement))? ?[:=] ?([^,;/|]{1,30})""",
    )
