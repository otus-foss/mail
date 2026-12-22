package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate

/*
 * The days of a settled mail that carry a time of day: beside the date, or on a line of its own that
 * says when the thing starts.
 */

/** A day still to come with its time. */
internal class TimedDay(
    val line: DateLine,
    val date: WrittenDate,
    val time: VisitTime,
    val days: Set<LocalDate>,
) {
    /** The visit of this day, unless its sentence or label gives it to something or somebody else. */
    fun mention(context: SourceContext): Mention? {
        val around = line.sentence(date.range)
        val said = line.folded.substring(around)
        // A document is dated today at the latest, so "Datum" before a later day heads the event.
        val dated = line.isDocumentDate(date) && days.any { it <= context.arrived }
        val standing =
            !dated &&
                !ASIDE.containsMatchIn(said) &&
                !speaksAgainst(line.around(date, time, around)) &&
                !isSomebodyElses(said, line.text.substring(around))
        val cue = Cue(DateKind.Event, date.range, time = time.value)
        return if (standing) line.mention(date, cue, follows = false, context) else null
    }
}

/** The dates of this line that a time stands beside. */
internal fun DateLine.timedDays(context: SourceContext): List<TimedDay> =
    dates.mapNotNull { date ->
        val days = daysAhead(date, context)
        val time = days.takeIf { it.isNotEmpty() }?.let { timeBeside(date, sentence(date.range)) }
        time?.let { TimedDay(this, date, it, days) }
    }

/**
 * "Datum: 20.03.2027" with "Beginn: 20:00 Uhr" below it: the mail's only day still ahead, at the one
 * time that a line of its own names as the start.
 */
internal fun List<DateLine>.daysAtTheNamedTime(context: SourceContext): List<TimedDay> {
    val start = mapNotNull { it.namedStart() }.distinctBy { it.value.start }.singleOrNull() ?: return emptyList()
    val ahead =
        flatMap { line -> line.dates.map { Triple(line, it, line.daysAhead(it, context)) } }
            .filter { (_, _, days) -> days.isNotEmpty() }
    val oneDay = ahead.map { (_, _, days) -> days }.distinct().size == 1
    val timed = ahead.map { (line, date, days) -> TimedDay(line, date, atDate(date, start), days) }
    return timed.takeIf { oneDay }.orEmpty()
}

private fun DateLine.daysAhead(
    date: WrittenDate,
    context: SourceContext,
): Set<LocalDate> =
    possibleDays(date, context.arrived, DateKind.Event)?.filter { it > context.arrived }?.toSet().orEmpty()

/** The time of another line, placed at the date so that the date's own sentence is what is cut. */
private fun atDate(
    date: WrittenDate,
    start: VisitTime,
): VisitTime = VisitTime(start.value.copy(end = date.range.last + 1), date.range.first)

/** The time of a line that is only a label for a start and a time: "Anpfiff 14.00 Uhr". */
private fun DateLine.namedStart(): VisitTime? {
    val label = START_LABEL.matchAt(folded, 0)?.takeIf { dates.isEmpty() }
    val time = label?.let { timeAfter(it.range.last) } ?: return null
    return VisitTime(time, label.range.last + 1).takeIf { AFTER_A_START.matches(folded.substring(time.end)) }
}

/** "Abfahrt: 07.00 Uhr, Parkplatz Mehrzweckhalle": a place may follow, with no other number. */
private val AFTER_A_START = Regex("""[ .!)|]*(?:, [^\d]{0,60})?""")

private val START_LABEL =
    Regex(
        """[-*•|> ]{0,4}(?:start|starts|start time|time|""" +
            """kick-?off|departs?|departure|curtain|beginn|anpfiff|anstoss|""" +
            """startzeit|abfahrt|uhrzeit|zeit|heure|debut|depart|ora|orario|inizio|partenza) ?[:|]? ?""",
    )
