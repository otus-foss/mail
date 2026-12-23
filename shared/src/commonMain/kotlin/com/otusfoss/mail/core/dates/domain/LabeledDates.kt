package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/** A date on the next line belongs to a label only when nothing else could claim it. */
internal fun labeled(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> =
    lines
        .getOrNull(index + 1)
        // Cells side by side are headings over columns, not one label over its value.
        ?.takeIf { lines[index].cells.count { cell -> !cell.isEmpty() } < 2 }
        ?.takeIf { it.isValueOf(lines[index]) && !inColumns(lines, index) }
        ?.takeIf { lines.getOrNull(index + 2)?.startsWithDate() != true }
        ?.takeIf { (index + 2..index + LINES_TO_A_PITCH).none { at -> lines.getOrNull(at)?.isSalesPitch() == true } }
        ?.let { labelOverDate(lines[index], it, context) }
        .orEmpty()

/**
 * Whether a table read cell by cell may have put all its labels first, so the date under the label
 * at [index] belongs to another one: the line above names a date too, or could be a label while
 * a second date stands alone further down.
 */
private fun inColumns(
    lines: List<DateLine>,
    index: Int,
): Boolean =
    lines.getOrNull(index - 1)?.let { above ->
        DATE_LABEL.matches(above.folded) ||
            (above.couldBeLabel() && lines.hasValue(index + 2 until index + 2 + LINES_DOWN))
    } ?: false

/** Whether a date opens one of the lines at [places], as a column's values do. */
private fun List<DateLine>.hasValue(places: IntRange): Boolean = places.any { getOrNull(it)?.startsWithDate() == true }

/** "24 February 2027 or earlier" is a value too. */
private fun DateLine.startsWithDate(): Boolean =
    dates.firstOrNull()?.let { date -> text.substring(0, date.range.first).all { it in AROUND_A_DATE } } == true

private fun DateLine.couldBeLabel(): Boolean =
    text.length <= LONGEST_LABEL && text.none { it.isDigit() } && text.last() !in ".!?"

private fun labelOverDate(
    label: DateLine,
    value: DateLine,
    context: SourceContext,
): List<Mention> {
    // The break between the two is a border as between two cells, and reads as a colon.
    val cells = listOf(label.text.indices, label.text.length + 1 until label.text.length + 1 + value.text.length)
    val joined = DateLine("${label.text} ${value.text}", cells)
    val last = joined.dates.lastIndex
    val before = joined.cuesBefore().filter { it.range.last < label.text.length } + label.headingCues()
    if (last < 0 || joined.crowded(last)) return emptyList()
    return joined.mentionsOf(last, before, emptyList(), context) + joined.movedMentions(context)
}

/** Under a trip's heading the line may go on to the station: "14 May 07:25 Gatwick". */
private fun DateLine.isValueOf(label: DateLine): Boolean =
    isLoneDate() || (startsWithTimedDate() && label.headingCues().any { it.stay })

private fun DateLine.startsWithTimedDate(): Boolean =
    startsWithDate() && dates.singleOrNull()?.let { timeAfter(it.range.last) } != null

private fun DateLine.isLoneDate(): Boolean {
    val date = dates.singleOrNull() ?: return false
    val end = timeAfter(date.range.last)?.end ?: (date.range.last + 1)
    return (text.substring(0, date.range.first) + text.substring(end)).all { it in AROUND_A_DATE }
}

/** "From £49. Book now." under a heading and its day sells them, and nobody has booked. */
private fun DateLine.isSalesPitch(): Boolean = PRICE_FROM.containsMatchIn(folded) && BOOK_NOW.containsMatchIn(folded)

private val PRICE_FROM =
    foldedRegex("""(?<![\p{L}])(?:from|ab|dès|da) (?:(?:chf|eur|gbp|€|£) ?\d|\d{1,6}(?:[.,]\d\d)? ?(?:chf|eur|€|£))""")
private val BOOK_NOW =
    wholeWords(listOf("book now", "jetzt buchen", "réservez(?: vite)?", "prenota(?: ora| subito)?"))

private const val LINES_TO_A_PITCH = 4
private const val AROUND_A_DATE = " .,;|*-()"
private const val LINES_DOWN = 8
private const val LONGEST_LABEL = 30
private val DATE_LABEL =
    foldedRegex(
        """(?:date|datum|data|rechnungsdatum|ausstellungsdatum|issued|issue date|invoice date|bill date|""" +
            """statement date|due date|renewal date|date de facture|date d'echeance|data fattura|""" +
            """data di scadenza|fällig am|zahlbar bis|emise le|emessa il) ?:?""",
    )
