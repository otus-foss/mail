package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * "Entro il" or "By" alone says nothing on its own. Beside a sum to pay it heads the day to pay by:
 * in the row under the sum, or in a column next to it.
 */

/** The due day under a bare limit word, when the line at [index] has a sum to pay beside it. */
internal fun dueBesideSum(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val line = lines[index]
    val found =
        when {
            line.isSettledRow() -> {
                null
            }

            line.dates.isEmpty() -> {
                lines.getOrNull(index + 1)?.let { line.columnUnder(it) }
            }

            else -> {
                // The word is looked for first, since the line above is only read for one that has it.
                line.cells
                    .filterNot { it.isEmpty() }
                    .takeIf { line.isBareLimit(it.first()) && lines.getOrNull(index - 1)?.asksForASum() == true }
                    ?.let { (label, value) ->
                        line.dates.singleOrNull { it.range.first in value }?.let { Triple(line, label, it) }
                    }
            }
        }
    val (value, label, date) = found ?: return emptyList()
    return listOfNotNull(value.mention(date, Cue(DateKind.Due, label), follows = false, context))
}

/** The date in the column of [row] that these headings head with a bare limit, beside a sum. */
private fun DateLine.columnUnder(row: DateLine): Triple<DateLine, IntRange, WrittenDate>? {
    val place = cells.indexOfFirst { isBareLimit(it) }
    val heads = place >= 0 && row.cells.size == cells.size && TO_PAY.containsMatchIn(folded)
    val date =
        row
            .takeIf { heads && MONEY.containsMatchIn(it.folded) && !it.isSettledRow(statusColumn()) }
            ?.dates
            ?.singleOrNull { it.range.first in row.cells[place] }
            ?: return null
    val value = DateLine("${text.substring(cells[place])}: ${row.text.substring(date.range)}")
    return value.dates.singleOrNull()?.let { Triple(value, 0 until cells[place].count(), it) }
}

private fun DateLine.isBareLimit(cell: IntRange): Boolean =
    !cell.isEmpty() && BARE_LIMIT.matches(folded.substring(cell).trim(' ', ':'))

private fun DateLine.asksForASum(): Boolean = TO_PAY.containsMatchIn(folded) && MONEY.containsMatchIn(folded)

private val BARE_LIMIT =
    foldedRegex(
        """by|before|no later than|bis(?: zum| spätestens)?|avant(?: le)?|au plus tard(?: le)?|entro(?: il)?""",
    )

private val TO_PAY =
    foldedRegex(
        """(?<![\p{L}])(?:pay|total|amount|zu zahlen|zu bezahlen|zahlbetrag|rechnungsbetrag|gesamtbetrag|""" +
            """à payer|à régler|montant|da pagare|da saldare|importo|totale)(?![\p{L}])""",
    )
