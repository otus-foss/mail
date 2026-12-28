package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.closingGroup

/*
 * The days and times that a block's labels head, on their line or on the next.
 */

/**
 * Which of a block's times speaks: a start or a departure, then a time of its own label, then one
 * that only stands beside the day, then the doors. A journey's arrival comes last and gives no time.
 */
internal enum class Rank { Arrival, Doors, Beside, Time, Start }

/**
 * A day a block states, on the line [at], with the place of its label, what the label [said] and a
 * time [beside] the day.
 */
internal class Day(
    val at: Int,
    val date: WrittenDate,
    val label: IntRange,
    val said: String = "",
    val beside: EventTime? = null,
)

internal class Hour(
    val at: Int,
    val time: EventTime,
    val rank: Rank,
)

/** The one day all the dates of these lines name, at its first place. */
internal fun List<DateLine>.onlyDay(context: SourceContext): Day? {
    val dated = indices.flatMap { at -> get(at).dates.map { at to it } }
    dated.map { possibleDays(it.second, context.arrived, DateKind.Event) }.distinct().singleOrNull() ?: return null
    return dated.first().let { (at, date) -> Day(at, date, date.range) }
}

/** The days that the [labels] on the line [at] head, on that line or at the start of the next. */
internal fun List<DateLine>.daysAt(
    at: Int,
    labels: Regex = BlockWords.dateLabel,
): List<Day> {
    val line = get(at)
    return line.labels(labels).mapNotNull { (label, said) ->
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
internal fun List<DateLine>.hoursAt(
    at: Int,
    journey: Boolean,
): List<Hour> {
    val line = get(at)
    return line.labels(BlockWords.timeLabel).mapNotNull { (label, said) ->
        val below = line.folded.substring(label.last + 1).all { it in BETWEEN }
        val value = if (below) getOrNull(at + 1) else line
        // "Abflug: 04.02.2027, 06:55" holds no 04:02.
        val time =
            value
                ?.timeFrom(if (below) 0 else label.last + 1)
                ?.takeUnless { found -> value.dates.any { found.end - 1 in it.range } }
        val rank = if (journey && BlockWords.arrivalHour.matches(said)) Rank.Arrival else rank(said)
        time?.let { Hour(if (below) at + 1 else at, it, rank) }
    }
}

/** A timetable's first row: the time under its departures, when a column of arrivals stands beside them. */
internal fun List<DateLine>.timetableHour(at: Int): Hour? {
    val heads = get(at)
    val names = heads.cells.map { heads.folded.substring(it) }
    val from = names.indexOfFirst { BlockWords.leavingColumn.matches(it) }
    val row =
        getOrNull(at + 1)?.takeIf {
            from >= 0 && heads.dates.isEmpty() && it.cells.size == names.size &&
                names.any(BlockWords.arrivalColumn::matches)
        }
    return row?.let { heads.timeUnder(from, it) }?.let { Hour(at + 1, it, Rank.Start) }
}

/** The labels of [pattern] on this line, each opening a cell or following a comma, with their words. */
private fun DateLine.labels(pattern: Regex): List<Pair<IntRange, String>> =
    cells.filterNot { it.isEmpty() }.flatMap { cell ->
        pattern
            .findAll(folded.substring(cell))
            .map { match ->
                val label = match.closingGroup
                (cell.first + label.first..cell.first + label.last) to match.groupValues[1]
            }.toList()
    }

/** The time that stands at [from], after a colon or the station a train leaves from. */
internal fun DateLine.timeFrom(from: Int): EventTime? {
    val gap = TIME_GAP.matchAt(text, from)?.value.orEmpty()
    return timeAfter(from + gap.length - 1, labelled = true)
}

/** The time that opens [cell], or the cells it spans. There is none when only what follows them has one. */
internal fun DateLine.timeIn(cell: IntRange): EventTime? = timeFrom(cell.first)?.takeIf { it.end <= cell.last + 1 }

/** Whether nothing but a time and a word in brackets follows [date] in its cell. */
private fun DateLine.endsCell(date: WrittenDate): Boolean {
    val cell = cells.firstOrNull { date.range.first in it } ?: return false
    val end = timeAfter(date.range.last)?.end ?: (date.range.last + 1)
    return end > cell.last || CELL_END.matches(folded.substring(end, cell.last + 1))
}

internal fun rank(label: String): Rank =
    when {
        BlockWords.doors.containsMatchIn(label) -> Rank.Doors
        BlockWords.start.containsMatchIn(label) -> Rank.Start
        else -> Rank.Time
    }

private const val BETWEEN = " :.|*-•>"
private const val AFTER_A_DAY = " ,|"

/** A form leads the eye from a label to its value with a row of dots. */
private const val DOTS = """(?:\.{3,60} ?)?"""

/** A window of the day may be said before its hours. */
private const val PART_OF_DAY =
    """(?:(?:[Vv]ormittags?|[Nn]achmittags?|[Mm]orgens|[Mm]orning|[Aa]fternoon|[Mm]atin(?:ée)?|[Aa]près-midi|""" +
        """[Mm]attina|[Pp]omeriggio),? )?"""

/** Separators and one weekday before the day. */
private val DAY_GAP = Regex("""[ :|,*=-]{0,4}$DOTS(?:\p{L}{2,10}[.']?,? )?""")

/** A station may stand before its time, with its code, platform, gate or terminal. */
private const val STOP_WORD =
    """(?:(?:[Pp]latform|[Gg]ate|[Tt]erminal|T|Gleis|Bahnsteig|[Vv]oie|[Qq]uai|[Bb]inario) ?\d{1,3}[A-Z]?|""" +
        """\([A-Z]{3}\)|\p{Lu}[\p{L}.'-]{0,20})"""
private val TIME_GAP = Regex("""[ :|=*-]{0,4}$DOTS$PART_OF_DAY(?:$STOP_WORD,? ){0,5}""")
private val CELL_END = Regex("""[ |.,)]{0,4}(?:\([^()]{1,25}\))?[ |.]{0,4}""")
