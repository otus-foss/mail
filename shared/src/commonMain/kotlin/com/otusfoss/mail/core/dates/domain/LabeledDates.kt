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

/** "24 February 2027 or earlier" is a value too. */
internal fun DateLine.startsWithDate(): Boolean =
    dates.firstOrNull()?.let { date -> text.substring(0, date.range.first).all { it in AROUND_A_DATE } } == true

private fun labelOverDate(
    label: DateLine,
    value: DateLine,
    context: SourceContext,
): List<Mention> {
    val joined = label.joinedTo(value)
    val last = joined.dates.lastIndex
    val before = joined.cuesOf(label)
    if (last < 0 || joined.crowded(last)) return emptyList()
    return joined.mentionsOf(last, before, emptyList(), context) + joined.movedMentions(context)
}

/** The break between the two is a border as between two cells, and reads as a colon. */
internal fun DateLine.joinedTo(value: DateLine): DateLine =
    DateLine("$text ${value.text}", listOf(text.indices, text.length + 1 until text.length + 1 + value.text.length))

/** The cues of this line that stand in the [label] it begins with. */
internal fun DateLine.cuesOf(label: DateLine): List<Cue> =
    cuesBefore().filter { it.range.last < label.text.length } + label.headingCues()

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
