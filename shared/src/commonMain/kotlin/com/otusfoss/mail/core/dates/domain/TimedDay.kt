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
                !line.marksTheDayOff(date) &&
                !ASIDE.containsMatchIn(said) &&
                !speaksAgainst(line.around(date, time, around)) &&
                !isSomebodyElses(said, line.text.substring(around))
        val cue = Cue(DateKind.Event, date.range, time = time.value)
        return if (standing) line.mention(date, cue, follows = false, context) else null
    }
}

/** The dates of the line at [index] that a time stands beside, or alone on the line below. */
internal fun List<DateLine>.timedDays(
    index: Int,
    context: SourceContext,
): List<TimedDay> {
    if (hasACellTooMany(index)) return emptyList()
    val line = get(index)
    val below = getOrNull(index + 1)?.onlyTime()
    return line.dates.mapNotNull { date ->
        val days = line.daysAhead(date, context)
        val time =
            days
                .takeIf { it.isNotEmpty() }
                ?.let {
                    line.timeBeside(date, line.sentence(date.range))
                        ?: (below ?: line.startNamedNext(date))?.let { atDate(date, it) }
                }
        time?.let { TimedDay(line, date, it, days) }
    }
}

/** "… on Friday 12 March. The coach leaves at 8.45": the next sentence says when it starts. */
private fun DateLine.startNamedNext(date: WrittenDate): VisitTime? {
    val next = sentence(date.range).last + 2
    val said = next.takeIf { it < folded.length }?.let { sentence(it..it) }
    return said
        ?.takeIf { dates.none { other -> other.range.first in it } }
        ?.let { STARTS_AT.find(folded.substring(it)) }
        ?.let { said.first + it.range.last }
        ?.let { at -> timeAfter(at, labelled = true)?.let { VisitTime(it, at + 1) } }
}

/** Who or what starts, and the word before its hour; the hour follows the match. */
private val STARTS_AT =
    Regex(
        """(?<![\p{L}])(?:(?:coach|bus|train|boat|match|show|doors|service|walk|tour|we|it) """ +
            """(?:leaves?|departs?|starts?|sets? off|kicks? off|begins?|opens?)|abfahrt|beginn|anpfiff|treffpunkt|""" +
            """(?:der )?(?:car|bus|zug) fahrt|(?:le )?(?:car|bus) part|depart|nous partons|rendez-vous|""" +
            """partenza|si parte|ritrovo|inizio)(?![\p{L}])[^.!?\d]{0,60}?(?<![\p{L}])(?:at|um|a|alle)? ?(?=\d)""",
    )

/** A line that is only a time or a range of them: "11:00 - 11:45" below its date. */
internal fun DateLine.onlyTime(): VisitTime? {
    val lead = TIME_LEAD.matchAt(folded, 0)
    val opens = lead != null || text.firstOrNull()?.isDigit() == true
    val time = timeAfter(lead?.range?.last ?: -1)?.takeIf { dates.isEmpty() && opens }
    return time?.takeIf { folded.substring(it.end).all { char -> char in " .!)|" } }?.let { VisitTime(it, 0) }
}

/** "at half past one (13:30)": the hour in words, then in figures. */
private val TIME_LEAD = Regex("""(?:at|um|a|alle) (?:[\p{L}' ]{0,30}\()?(?=\d)""")

/**
 * "Datum: 20.03.2027" with "Beginn: 20:00 Uhr" below it: the mail's only day still ahead, at the one
 * time that a line of its own names as the start.
 */
internal fun List<DateLine>.daysAtTheNamedTime(context: SourceContext): List<TimedDay> {
    // The lines are searched for a start only once one of them writes a day.
    val start =
        takeIf { lines -> lines.any { it.dates.isNotEmpty() } }
            ?.distinct()
            ?.mapNotNull { it.namedStart() }
            ?.distinctBy { it.value.start }
            ?.singleOrNull()
            ?: return emptyList()
    val ahead =
        flatMap { line -> line.dates.map { Triple(line, it, line.daysAhead(it, context)) } }
            .filter { (line, date, days) ->
                // "The Leeds date on 14 November has been cancelled" names no second day to go to.
                days.isNotEmpty() && nothingIsOff(line.folded.substring(line.sentence(date.range)))
            }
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
internal fun DateLine.namedStart(): VisitTime? {
    val label = START_LABEL.matchAt(folded, 0)?.takeIf { dates.isEmpty() }
    val time = label?.let { timeAfter(it.range.last) } ?: return null
    return VisitTime(time, label.range.last + 1).takeIf { AFTER_A_START.matches(folded.substring(time.end)) }
}

/** "Abfahrt: 07.00 Uhr, Parkplatz Mehrzweckhalle": a place may follow, with no other number. */
private val AFTER_A_START =
    Regex("""[ .!)|]*(?:, [^\d]{0,60})?(?:,? ?\(?(?:einlass|turoffnung|doors|portes|apertura)[^,;]{0,30})?""")

private val START_LABEL =
    Regex(
        """[-*•|> ]{0,4}(?:start|starts|start time|time|""" +
            """kick-?off|departs?|departure|curtain|beginn|anpfiff|anstoss|""" +
            """(?:doors [\d.: apm]{3,10}, )?show(?: starts)?|""" +
            """startzeit|abfahrt|uhrzeit|zeit|heure|debut|depart|ora|orario|inizio|partenza) ?[:|]? ?""",
    )
