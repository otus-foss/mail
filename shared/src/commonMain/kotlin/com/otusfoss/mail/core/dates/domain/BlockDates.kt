package com.otusfoss.mail.core.dates.domain

import kotlin.math.abs

/*
 * A block of labels and values, as a booking or an appointment sets out its day and its time: "Date"
 * near "Start", in any order and with other rows between, one value per line, cells side by side, or
 * headings over rows. A receipt prints a date and a time too, so the mail must speak of a gathering.
 */

/**
 * Which of a block's times speaks: a start or a departure, then a time of its own label, then one
 * that only stands beside the day, and the doors last.
 */
private enum class Rank { Doors, Beside, Time, Start }

/**
 * A day a block states, on the line [at], with the place of its label, what the label [said] and a
 * time [beside] the day.
 */
private class Day(
    val at: Int,
    val date: WrittenDate,
    val label: IntRange,
    val said: String = "",
    val beside: EventTime? = null,
)

private class Hour(
    val at: Int,
    val time: EventTime,
    val rank: Rank,
)

/** The visits, trips and shows whose day and time the blocks of [lines] set out. */
internal fun blockDates(
    lines: List<DateLine>,
    context: SourceContext,
): List<Mention> {
    if (lines.all { it.dates.isEmpty() }) return emptyList()
    return labelledDays(lines, context) +
        lines.indices.flatMap { tableDays(lines, it, context) + tripDay(lines, it, context) }
}

private fun labelledDays(
    lines: List<DateLine>,
    context: SourceContext,
): List<Mention> {
    val hours = lines.indices.flatMap(lines::hoursAt)
    val days =
        lines.indices.flatMap(lines::daysAt).ifEmpty {
            // "Departure: 07.00" under a sentence that names the day.
            listOfNotNull(lines.onlyDay(context).takeIf { hours.any { it.rank == Rank.Start } })
        }
    return days.mapNotNull { day ->
        // "Sailing: Friday, 14:20" states its start, "Date: Friday, 14:20" only a time beside it.
        val beside = day.beside?.let { Hour(day.at, it, if (rank(day.said) == Rank.Start) Rank.Start else Rank.Beside) }
        val hour =
            (hours.filter { abs(it.at - day.at) <= REACH_LINES } + listOfNotNull(beside))
                .maxWithOrNull(compareBy<Hour> { it.rank }.thenBy { -abs(it.at - day.at) }.thenBy { it.at >= day.at })
                ?: return@mapNotNull null
        val block = minOf(day.at, hour.at)..maxOf(day.at, hour.at)
        // A time that only stands beside a date is a show's or a journey's, and today's is when it was bought.
        val mention = lines.visit(day, hour.time, block, context, showsOnly = hour.rank == Rank.Beside)
        mention?.takeUnless { hour.rank == Rank.Beside && context.arrived in it.days }?.let {
            if (BlockWords.leaving.matches(day.said)) it.asDeparture() else it
        }
    }
}

/** The one day all the dates of these lines name, at its first place. */
private fun List<DateLine>.onlyDay(context: SourceContext): Day? {
    val dated = indices.flatMap { at -> get(at).dates.map { at to it } }
    dated.map { possibleDays(it.second, context.arrived, DateKind.Event) }.distinct().singleOrNull() ?: return null
    return dated.first().let { (at, date) -> Day(at, date, date.range) }
}

/** The days that the labels on the line [at] head, on that line or at the start of the next. */
private fun List<DateLine>.daysAt(at: Int): List<Day> {
    val line = get(at)
    return line.labels(BlockWords.dateLabel).mapNotNull { (label, said) ->
        val rest = line.folded.substring(label.last + 1)
        val below = rest.all { it in BETWEEN }
        val value = if (below) getOrNull(at + 1) else line
        val from = if (below) 0 else label.last + 1
        val date =
            value
                ?.dates
                ?.firstOrNull { it.range.first >= from }
                ?.takeIf { DAY_GAP.matches(value.folded.substring(from, it.range.first)) && value.endsCell(it) }
        date?.let {
            val on = if (below) at + 1 else at
            Day(on, it, if (below) it.range else label, said, value.timeAfter(it.range.last) ?: timeBelow(on, it))
        }
    }
}

/** A time alone on the line under the day, which ends its own line. */
private fun List<DateLine>.timeBelow(
    at: Int,
    date: WrittenDate,
): EventTime? =
    getOrNull(at + 1)
        ?.takeIf { get(at).folded.substring(date.range.last + 1).all { it in AFTER_A_DAY } }
        ?.takeIf { BlockWords.bareTime.matches(it.folded) }
        ?.timeFrom(0)

/** The times that the labels on the line [at] head, on that line or at the start of the next. */
private fun List<DateLine>.hoursAt(at: Int): List<Hour> {
    val line = get(at)
    return line.labels(BlockWords.timeLabel).mapNotNull { (label, said) ->
        val below = line.folded.substring(label.last + 1).all { it in BETWEEN }
        val value = if (below) getOrNull(at + 1) else line
        val time = value?.timeFrom(if (below) 0 else label.last + 1)
        time?.let { Hour(if (below) at + 1 else at, it, rank(said)) }
    }
}

/**
 * The rows under headings that name a column of days and one of times. Of several rows on one day
 * the first says when to be there, and a row of arrivals says nothing.
 */
private fun tableDays(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val headings = lines[index]
    if (headings.cells.size < 2 || headings.dates.isNotEmpty()) return emptyList()
    val names = headings.cells.map { headings.folded.substring(it) }
    val dayColumn = names.indexOfFirst { BlockWords.dateHeading.matches(it) }
    val timeColumn =
        names.indices
            .filter { BlockWords.timeHeading.matches(names[it]) }
            .maxByOrNull { rank(names[it]) }
    if (dayColumn < 0 || timeColumn == null) return emptyList()
    return (index + 1..index + MOST_ROWS)
        .asSequence()
        .takeWhile { lines.getOrNull(it)?.cells?.size == headings.cells.size }
        .mapNotNull { at ->
            val row = lines[at]
            val date = row.dates.singleOrNull { it.range.first in row.cells[dayColumn] } ?: return@mapNotNull null
            val cell = row.cells[timeColumn]
            val time =
                row
                    .timeFrom(
                        cell.first,
                    ).takeUnless { BlockWords.arrivalTime.containsMatchIn(row.folded.substring(cell)) }
            time?.let { lines.visit(Day(at, date, date.range), it, index..at, context) }
        }.toList()
        .firstOfEachDay()
}

/** "Outbound, Saturday 3 April" over rows that each open with a time: the first is when to leave. */
private fun tripDay(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val heading = lines[index]
    val date =
        heading.dates.singleOrNull()?.takeIf { BlockWords.outbound.containsMatchIn(heading.folded) }
            ?: return emptyList()
    val row =
        lines.getOrNull(index + 1)?.takeIf {
            it.cells.size > 1 &&
                BlockWords.bareTime.matches(it.folded.substring(it.cells.first()))
        }
    val time = row?.timeFrom(0) ?: return emptyList()
    return listOfNotNull(lines.visit(Day(index, date, date.range), time, index..index + 1, context)).firstOfEachDay()
}

private fun List<Mention>.firstOfEachDay(): List<Mention> = distinctBy { it.days }.map { it.asDeparture() }

/** Of the days a trip leaves on the earliest is the one, and its time is when to be there. */
private fun Mention.asDeparture(): Mention = Mention(kind, days, time, words, earliest = true, leaves = true)

/** The visit on [day] at [time], when the mail or the rows of the [block] speak of one. */
private fun List<DateLine>.visit(
    day: Day,
    time: EventTime,
    block: IntRange,
    context: SourceContext,
    showsOnly: Boolean = false,
): Mention? {
    val line = get(day.at)
    val rows = (block.first - ROWS_AROUND..block.last + ROWS_AROUND).mapNotNull(::getOrNull)
    val days = possibleDays(day.date, context.arrived, DateKind.Event)
    if (days == null || !context.speaksOfAGathering(rows.joinToString(" ") { it.folded }, showsOnly)) return null
    val words = line.quote(day.label, day.date.range, day.date.range.last + 1, follows = false)
    return Mention(DateKind.Event, days, time, words)
}

/**
 * The subject, the first lines or the rows name a visit, a trip or a show, and none of them speaks of
 * goods, a payment, a sign-in or a survey. An order or a sum is no visit's, but a ticket has both.
 */
private fun SourceContext.speaksOfAGathering(
    rows: String,
    showsOnly: Boolean,
): Boolean {
    val said = "$subject ${words.opening} $rows"
    if (BlockWords.anotherMatter.containsMatchIn(subject) ||
        BlockWords.anotherMatter.containsMatchIn(rows)
    ) {
        return false
    }
    if (BlockWords.showOrTrip.containsMatchIn(said)) return true
    return !showsOnly && BlockWords.visit.containsMatchIn(said) && !BlockWords.orderOrSum.containsMatchIn(said)
}

/** The labels of [pattern] on this line, each opening a cell or following a comma, with their words. */
private fun DateLine.labels(pattern: Regex): List<Pair<IntRange, String>> =
    cells.filterNot { it.isEmpty() }.flatMap { cell ->
        pattern
            .findAll(folded.substring(cell))
            .map { match ->
                val label = checkNotNull(match.groups[1])
                (cell.first + label.range.first..cell.first + label.range.last) to label.value
            }.toList()
    }

/** The time that stands at [from], after a colon or the station a train leaves from. */
private fun DateLine.timeFrom(from: Int): EventTime? {
    val gap = TIME_GAP.matchAt(text, from)?.value.orEmpty()
    return timeAfter(from + gap.length - 1, labelled = true)
}

/** Whether nothing but a time and a word in brackets follows [date] in its cell. */
private fun DateLine.endsCell(date: WrittenDate): Boolean {
    val cell = cells.firstOrNull { date.range.first in it } ?: return false
    val end = timeAfter(date.range.last)?.end ?: (date.range.last + 1)
    return end > cell.last || CELL_END.matches(folded.substring(end, cell.last + 1))
}

private fun rank(label: String): Rank =
    when {
        BlockWords.doors.containsMatchIn(label) -> Rank.Doors
        BlockWords.start.containsMatchIn(label) -> Rank.Start
        else -> Rank.Time
    }

private const val REACH_LINES = 6
private const val ROWS_AROUND = 2
private const val MOST_ROWS = 8
private const val BETWEEN = " :|*-•>"
private const val AFTER_A_DAY = " ,|"

/** Separators and one weekday before the day. */
private val DAY_GAP = Regex("""[ :|,*=-]{0,4}(?:\p{L}{2,10}\.?,? )?""")
private val TIME_GAP = Regex("""[ :|=*-]{0,4}(?:\p{Lu}[\p{L}.'-]{0,20} ){0,3}""")
private val CELL_END = Regex("""[ |.,)]{0,4}(?:\([^()]{1,25}\))?[ |.]{0,4}""")
