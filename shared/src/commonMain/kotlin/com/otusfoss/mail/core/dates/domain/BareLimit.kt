package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * "Entro il" or "By" alone says nothing on its own. Beside a sum to pay it heads the day to pay by:
 * in the row under the sum, or in a column next to it.
 */

/** The due days under a bare limit word, when the line at [index] has a sum to pay beside it. */
internal fun dueBesideSum(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val line = lines[index]
    return when {
        line.isSettledRow() -> {
            emptyList()
        }

        line.dates.isEmpty() -> {
            val rows = (index + 1..index + MOST_TABLE_ROWS).asSequence().mapNotNull(lines::getOrNull)
            line.columnUnder(rows, context).earliestAhead(context.arrived)
        }

        else -> {
            listOfNotNull(line.besideTheSum(lines.getOrNull(index - 1), context))
        }
    }
}

/** The day of a row that opens with a bare limit, under the row of the [sum]. */
private fun DateLine.besideTheSum(
    sum: DateLine?,
    context: SourceContext,
): Mention? =
    // The word is looked for first, since the line above is only read for one that has it.
    cells
        .filterNot { it.isEmpty() }
        .takeIf { isBareLimit(it.first()) && sum?.asksForASum() == true }
        ?.let { (label, value) ->
            dates
                .singleOrNull { it.range.first in value }
                ?.let { mention(it, Cue(DateKind.Due, label), follows = false, context) }
        }

/** The dates in the column that these headings head with a bare limit, in each row with a sum. */
private fun DateLine.columnUnder(
    rows: Sequence<DateLine>,
    context: SourceContext,
): List<Mention> {
    val place = cells.indexOfFirst { isBareLimit(it) }
    if (place < 0 || !namesASumToPay()) return emptyList()
    return rows
        .takeWhile { it.cells.size == cells.size }
        .filter { it.holdsASum() && !it.isSettledRow(statusColumn()) }
        .mapNotNull { row ->
            val date = row.dates.singleOrNull { it.range.first in row.cells[place] } ?: return@mapNotNull null
            val value = DateLine("${text.substring(cells[place])}: ${row.text.substring(date.range)}")
            val label = 0 until cells[place].count()
            value.dates.singleOrNull()?.let { value.mention(it, Cue(DateKind.Due, label), follows = false, context) }
        }.toList()
}

private fun DateLine.isBareLimit(cell: IntRange): Boolean =
    !cell.isEmpty() && BARE_LIMIT.matches(folded.substring(cell).trim(' ', ':'))

private fun DateLine.asksForASum(): Boolean = namesASumToPay() && holdsASum()

/** Money paid back or paid already is no sum to pay. */
private fun DateLine.namesASumToPay(): Boolean =
    cells.any { cell ->
        val words = folded.substring(cell)
        TO_PAY.containsMatchIn(words) && !NOT_OWED.containsMatchIn(words)
    }

/** Cell by cell: a figure may hold spaces, so "0.00" would take in the day beside it. */
private fun DateLine.holdsASum(): Boolean =
    cells.any { cell -> MONEY.findAll(folded.substring(cell)).any { sum -> sum.value.any { it in '1'..'9' } } }

private val BARE_LIMIT =
    foldedRegex(
        """by|before|no later than|bis(?: zum| spätestens)?|avant(?: le)?|au plus tard(?: le)?|entro(?: il)?""",
    )

private val TO_PAY =
    foldedRegex(
        """(?<![\p{L}])(?:pay|total|amount|zu zahlen|zu bezahlen|zahlbetrag|rechnungsbetrag|gesamtbetrag|""" +
            """à payer|à régler|montant|da pagare|da saldare|importo|totale)(?![\p{L}])""",
    )

private val NOT_OWED =
    foldedRegex(
        """(?<![\p{L}])(?:refund\p{L}{0,3}|paid|credited|credit note|bezahlt\p{L}{0,3}|\p{L}{0,12}erstattung|""" +
            """gutschrift|remboursée?|remboursement|montant payé|réglée?|rimborso|rimborsat[oa]|pagat[oa]|""" +
            """saldat[oa])(?![\p{L}])""",
    )
