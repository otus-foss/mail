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
    val under = lines.getOrNull(index - 1)?.asksForASum() == true
    val found =
        if (line.dates.isEmpty()) {
            lines.getOrNull(index + 1)?.let { line.columnUnder(it) }
        } else {
            line.cells
                .firstOrNull { !it.isEmpty() }
                ?.takeIf { under && line.isBareLimit(it) }
                ?.let { label -> line.dates.singleOrNull()?.let { Triple(line, label, it) } }
        }
    val (value, label, date) = found ?: return emptyList()
    return listOfNotNull(value.mention(date, Cue(DateKind.Due, label), follows = false, context))
}

/** The date in the column of [row] that these headings head with a bare limit, beside a sum. */
private fun DateLine.columnUnder(row: DateLine): Triple<DateLine, IntRange, WrittenDate>? {
    if (row.cells.size != cells.size || !TO_PAY.containsMatchIn(folded) ||
        !MONEY.containsMatchIn(row.folded)
    ) {
        return null
    }
    val place = cells.indexOfFirst { isBareLimit(it) }.takeIf { it >= 0 } ?: return null
    val date = row.dates.singleOrNull { it.range.first in row.cells[place] } ?: return null
    val said = "${text.substring(cells[place])}: ${text(row, date)}"
    val value = DateLine(said)
    return value.dates.singleOrNull()?.let { Triple(value, 0 until cells[place].count(), it) }
}

private fun text(
    row: DateLine,
    date: WrittenDate,
): String = row.text.substring(date.range)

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
