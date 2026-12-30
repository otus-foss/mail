package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/**
 * Whether a table read cell by cell may have put all its labels first, so the date under the label
 * at [index] belongs to another one: the line above names a date too, or could be a label while
 * a second date stands alone further down, under no label of its own.
 */
internal fun inColumns(
    lines: List<DateLine>,
    index: Int,
): Boolean =
    lines.getOrNull(index - 1)?.let { above ->
        DATE_LABEL.matches(above.folded) ||
            (above.couldBeLabel() && lines.hasLooseValue(index + 2 until index + 2 + LINES_DOWN))
    } ?: false

/** Whether the first date that opens one of the lines at [places] stands under another value, as in a column. */
private fun List<DateLine>.hasLooseValue(places: IntRange): Boolean =
    places.firstOrNull { getOrNull(it)?.startsWithDate() == true }?.let { !this[it - 1].heads(this[it]) } ?: false

private fun DateLine.heads(value: DateLine): Boolean =
    DATE_LABEL.matches(folded) || joinedTo(value).cuesOf(this).isNotEmpty()

private fun DateLine.couldBeLabel(): Boolean =
    text.length <= LONGEST_LABEL && text.none { it.isDigit() } && text.last() !in ".!?"

private const val LINES_DOWN = 8
private const val LONGEST_LABEL = 30
private val DATE_LABEL =
    foldedRegex(
        """(?:date|datum|data|rechnungsdatum|ausstellungsdatum|issued|issue date|invoice date|bill date|""" +
            """statement date|due date|renewal date|date de facture|date d'echeance|data fattura|""" +
            """data di scadenza|fällig am|zahlbar bis|emise le|emessa il) ?:?""",
    )
