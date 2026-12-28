package com.otusfoss.mail.core.dates.domain

/*
 * A leg of a trip or a hire, however its cells were cut into lines: the leg's heading with its day
 * over a time to leave at, or the word for leaving over a day and then its time.
 */

/**
 * "Outbound, Saturday 3 April" with the first time to leave at within the next lines, under a flight
 * number or a table's headings.
 */
internal fun tripDay(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val heading = lines[index]
    val date = heading.dates.singleOrNull()?.takeIf { BlockWords.outbound.containsMatchIn(heading.folded) }
    val headings = (index + 1..index + LINES_TO_A_TIME).mapNotNull(lines::getOrNull).firstOrNull { it.headsHours() }
    val (at, time) =
        date?.let {
            (index + 1..index + LINES_TO_A_TIME)
                .asSequence()
                .takeWhile { at -> lines.getOrNull(at)?.dates?.isEmpty() == true }
                .firstNotNullOfOrNull { at -> lines[at].timeToLeave(headings)?.let { at to it } }
        } ?: return emptyList()
    return lines.leg(Day(index, date, date.range), time, index..at, pair = false, context)
}

/**
 * "Depart", "Collect" or "Andata" over a day of its own and then its time, with a place between
 * or not. "Pick-up" and "Drop-off" side by side over two cells come apart line by line, the first
 * one first, and it is when to be there.
 */
internal fun departureDay(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val label = lines[index]
    val leaves = label.dates.isEmpty() && label.cells.any { BlockWords.departing.matches(label.folded.substring(it)) }
    val day =
        (index + 1..index + LINES_TO_A_TIME)
            .takeIf { leaves }
            ?.firstNotNullOfOrNull { at -> lines.getOrNull(at)?.loneDate()?.let { Day(at, it, it.range) } }
    val time = day?.let { lines.getOrNull(it.at + 1)?.timeToLeave() }
    return time?.let { lines.leg(day, it, index..day.at + 1, label.isTwoTripEnds(), context) }.orEmpty()
}

/**
 * A trip with a way back, or with its two ends side by side, is a trip whatever the mail says of
 * orders. Any other has to show that it is a gathering.
 */
private fun List<DateLine>.leg(
    day: Day,
    time: EventTime,
    block: IntRange,
    pair: Boolean,
    context: SourceContext,
): List<Mention> {
    val certain = (pair || any { it.headsTheWayBack() }) && !BlockWords.anotherMatter.containsMatchIn(context.subject)
    val found = if (certain) outing(day, time, context) else visit(day, time, block, context)
    return listOfNotNull(found).firstOfEachDay()
}

/**
 * The time of a line that says when to leave: one of its cells opens with it, and it names no other.
 * Under [headings] it is the departure's cell, and none when they head only other hours.
 */
private fun DateLine.timeToLeave(headings: DateLine? = null): EventTime? {
    if (BlockWords.notLeaving.containsMatchIn(folded)) return null
    val names = headings?.let { it.cells.map(it.folded::substring) }.orEmpty()
    val leaving = names.indexOfFirst(BlockWords.leavingColumn::matches)
    val under =
        when {
            names.isEmpty() -> cells
            leaving >= 0 && cells.size == names.size -> listOf(cells[leaving])
            else -> emptyList()
        }
    val cell = under.firstOrNull { BlockWords.bareTime.matchesAt(folded, it.first) }
    return cell?.let { timeFrom(it.first) }
}

/** Whether this line heads columns of hours: of leaving, of boarding or of arriving. */
private fun DateLine.headsHours(): Boolean =
    cells.size > 1 &&
        cells.map(folded::substring).any {
            BlockWords.leavingColumn.matches(it) || BlockWords.arrivalColumn.matches(it) ||
                BlockWords.notLeaving.containsMatchIn(it)
        }

private fun DateLine.headsTheWayBack(): Boolean =
    BlockWords.homeward.matches(folded.substring(cells.first())) || headsADatedWayBack()

/** "Retour dimanche 13 juin": the word for the way back and its day, in one cell or in two. */
private fun DateLine.headsADatedWayBack(): Boolean {
    val word = BlockWords.homeward.matchAt(folded, 0)
    val date = dates.singleOrNull()?.takeIf { word != null && it.range.first > word.range.last }
    return word != null && date != null && folded.substring(word.range.last + 1, date.range.first).isBlank()
}

private fun DateLine.isTwoTripEnds(): Boolean {
    val names = cells.filterNot { it.isEmpty() }.map { folded.substring(it) }
    return names.size == 2 && names.distinct().size == 2 && names.all(BlockWords.tripEnd::matches)
}

/** The one date of a line that holds nothing else than it and its weekday. */
private fun DateLine.loneDate(): WrittenDate? =
    dates.singleOrNull()?.takeIf {
        DAY_ALONE.matches(folded.substring(0, it.range.first)) && it.range.last == folded.lastIndex
    }

/** "Sat 27 Mar, SK 418, Manchester 07:05 to Lisbon": a flight's number and place before its time. */
internal fun DateLine.legTime(date: WrittenDate): EventTime? {
    val leg = LEG.matchAt(text, date.range.last + 1) ?: return null
    return timeAfter(leg.range.last, labelled = true)?.takeIf { ON_TO.matchesAt(text, it.end) }
}

/** A flight number, a place or a row of headings may stand before the time. */
private const val LINES_TO_A_TIME = 3

private val DAY_ALONE = Regex("""(?:\p{L}{2,10}\.?,? )?""")

private val LEG = Regex(""",? [A-Z]{2} ?\d{2,4},? (?:\p{Lu}[\p{L}.'-]{0,20},? ){1,3}(?=\d)""")
private val ON_TO = Regex(""" ?(?:to|nach|vers|per|->|→|-) \p{Lu}""")
