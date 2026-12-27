package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import kotlinx.datetime.LocalDate

/*
 * A course's numbered dates or a tour's numbered days: "1 | 25.05.2027 | 17:45" in a table, or
 * "Day 1, Tuesday 14 September" over the day's programme. A settled mail's series starts on the first
 * of them that is still to come. So does one written as a list: "we meet on 3, 10 and 17 March".
 */

/** The first day still to come of the series [lines] number from one, with its time. */
internal fun seriesStart(
    lines: List<DateLine>,
    context: SourceContext,
): Mention? {
    val series =
        lines.indices
            .mapNotNull { lines.numberedDay(it, context) }
            .dropWhile { it.number != 1 }
            .withIndex()
            .takeWhile { (at, day) -> day.number == at + 1 }
            .map { it.value }
    return series
        .takeIf { found -> found.map { it.days }.distinct().size > 1 }
        ?.firstNotNullOfOrNull { row -> row.mention?.takeIf { row.isToCome(context.arrived) } }
}

/** The lists of days [lines] write of sessions, and not of opening days, holidays or a choice. */
internal fun listedSessions(
    lines: List<DateLine>,
    context: SourceContext,
): List<Mention> =
    lines.distinct().flatMap { line ->
        line.dates.filter { it.inTurn && line.tellsOfSessions(it) }.mapNotNull { date ->
            line.mention(date, Cue(DateKind.Event, date.range), follows = false, context)
        }
    }

private fun DateLine.tellsOfSessions(date: WrittenDate): Boolean {
    val said = sentenceText(date.range)
    return OF_SESSIONS.containsMatchIn(said) && !NO_SERIES.containsMatchIn(said) &&
        !said.trimEnd().endsWith('?') && nothingIsOff(said)
}

private class NumberedDay(
    val number: Int,
    val days: Set<LocalDate>,
    val mention: Mention?,
) {
    /** The day the mail arrived counts for a session with a time: tonight's class is still to come. */
    fun isToCome(arrived: LocalDate): Boolean = days.any { it > arrived || (it == arrived && mention?.time != null) }
}

/**
 * A line that opens with its number and its day, with the time beside it or opening the next line.
 * A row under the headings of sessions needs no time, and may go on to say what the session is.
 */
private fun List<DateLine>.numberedDay(
    at: Int,
    context: SourceContext,
): NumberedDay? {
    val line = get(at)
    val date = line.dates.singleOrNull() ?: return null
    val number = NUMBERED.matchEntire(line.folded.substring(0, date.range.first))?.groupValues?.get(1)
    val session = isUnderSessionHeadings(at)
    // In a column of times "18.00" is one.
    val beside = line.timeAfter(date.range.last, labelled = session)
    val time = beside ?: getOrNull(at + 1)?.openingTime()
    // A row that goes on in words may be a list of anything that falls due.
    val bare = line.folded.substring(beside?.end ?: (date.range.last + 1)).none { it.isLetter() }
    val cue =
        Cue(DateKind.Event, date.range, time = time)
            .takeIf { number != null && (session || (time != null && bare)) && nothingIsOff(line.folded) }
    val days = possibleDays(date, context.arrived, DateKind.Event)
    val mention = cue?.let { line.mention(date, it, follows = false, context) }
    // A row whose day has passed gives no mention, and still counts in the numbering.
    return cue
        ?.takeIf { mention != null || days == null }
        ?.let { NumberedDay(checkNotNull(number).toInt(), days.orEmpty(), mention) }
}

internal fun List<DateLine>.isUnderSessionHeadings(at: Int): Boolean =
    (maxOf(0, at - MOST_TABLE_ROWS) until at).map(::get).any {
        it.cells.size == get(at).cells.size && it.headsSessions()
    }

/** Whether this line is the headings of a table with a row for each session. */
internal fun DateLine.headsSessions(): Boolean =
    cells.size > 1 && dates.isEmpty() && SESSION_HEADING.matchesAt(folded, 0)

/** A visit on a row of such a table, of whose rows only the earliest speaks. */
internal fun Mention.asSession(): Mention =
    if (kind == DateKind.Event) Mention(kind, days, time, words, earliest = true, leaves, anew) else this

/** The time a line of a day's programme opens with. */
private fun DateLine.openingTime(): EventTime? =
    takeIf { dates.isEmpty() && BlockWords.bareTime.matchesAt(folded, 0) }?.timeFrom(0)

private const val SESSIONS =
    """session|class|lesson|week|teil|kursteil|kurstag|abend|lektion|modul|module|termin|séance|""" +
        """cours|semaine|lezione|incontro|serata|modulo|settimana|day|tag|jour|giorno"""

private val NUMBERED = foldedRegex("""(?:(?:$SESSIONS) )?(\d{1,2})[.):]?[ \t]?""")
private val SESSION_HEADING = foldedRegex("""(?:$SESSIONS|nr\.?|n°)(?![\p{L}])""")

private val OF_SESSIONS =
    foldedRegex(
        """(?<![\p{L}])(?:meet(?:ing)?s?|sessions?|class(?:es)?|lessons?|courses?|workshops?|evenings?|""" +
            """mornings?|rehearsals?|training|see you|dates|booked|registered|enrolled|""" +
            """\p{L}{0,12}kurs\p{L}{0,8}|\p{L}{0,12}termine?n?|""" +
            """treffen|sehen uns|daten|\p{L}{0,12}tagen?|\p{L}{0,12}abende?n?|""" +
            """unterricht|findet|gebucht|angemeldet|""" +
            """retrouv\p{L}{1,6}|séances?|cours|ateliers?|stages?|formations?|rencontres?|a lieu|soirées?|""" +
            """inscri\p{L}{1,6}|vediamo|incontri|lezioni|cors[oi]|giorni|serate|laboratorio|iscri\p{L}{1,6})""" +
            """(?![\p{L}])""",
    )

/** Days something is open or shut, and days to pick one of, are no series. */
private val NO_SERIES =
    foldedRegex(
        """(?<![\p{L}])(?:closed|closures?|open(?:ing|s)?|holidays?|choose|choice|either|options?|""" +
            """available|offers?|except|delivery|collection|geschlossen|geöffnet|öffnung\p{L}{0,8}|offen|""" +
            """feiertage?n?|wahl|wählen|zur auswahl|ausser|abfuhr|fermée?s?|fermeture|ouvert\p{L}{0,4}|""" +
            """choix|choisi\p{L}{0,4}|sauf|collecte|chius\p{L}{1,4}|apert\p{L}{1,4}|scegli\p{L}{0,4}|""" +
            """scelta|festiv\p{L}{1,4}|tranne|raccolta)(?![\p{L}])""",
    )
