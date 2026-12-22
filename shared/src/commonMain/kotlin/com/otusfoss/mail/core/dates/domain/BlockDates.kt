package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords
import kotlin.math.abs

/*
 * A block of labels and values, as a booking or an appointment sets out its day and its time: "Date"
 * near "Start", in any order and with other rows between, one value per line, cells side by side, or
 * headings over rows. It needs a label for the time, since a receipt prints a date and a time too.
 */

/** Which of a block's times speaks: a start before a plain time, and both before the doors. */
private enum class Rank { Doors, Time, Start }

/** A day a block states, on the line [at], with the place of the label it stands under. */
private class Day(
    val at: Int,
    val date: WrittenDate,
    val label: IntRange,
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
    val days = lines.indices.flatMap(lines::daysAt)
    if (days.isEmpty()) return emptyList()
    val hours = lines.indices.flatMap(lines::hoursAt)
    return days.mapNotNull { day ->
        val hour =
            hours
                .filter { abs(it.at - day.at) <= REACH_LINES }
                .maxWithOrNull(compareBy<Hour> { it.rank }.thenBy { -abs(it.at - day.at) }.thenBy { it.at >= day.at })
                ?: return@mapNotNull null
        val block = minOf(day.at, hour.at)..maxOf(day.at, hour.at)
        lines.visit(day, hour.time, block, context)
    }
}

/** The days that the labels on the line [at] head, on that line or at the start of the next. */
private fun List<DateLine>.daysAt(at: Int): List<Day> {
    val line = get(at)
    return line.labels(DATE_LABEL).mapNotNull { (label, _) ->
        val rest = line.folded.substring(label.last + 1)
        val below = rest.all { it in BETWEEN }
        val value = if (below) getOrNull(at + 1) else line
        val from = if (below) 0 else label.last + 1
        val date =
            value
                ?.dates
                ?.firstOrNull { it.range.first >= from }
                ?.takeIf { DAY_GAP.matches(value.folded.substring(from, it.range.first)) && value.endsCell(it) }
        date?.let { Day(if (below) at + 1 else at, it, if (below) it.range else label) }
    }
}

/** The times that the labels on the line [at] head, on that line or at the start of the next. */
private fun List<DateLine>.hoursAt(at: Int): List<Hour> {
    val line = get(at)
    return line.labels(TIME_LABEL).mapNotNull { (label, said) ->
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
    val dayColumn = names.indexOfFirst { DATE_HEADING.matches(it) }
    val timeColumn =
        names.indices
            .filter { TIME_HEADING.matches(names[it]) }
            .maxByOrNull { rank(names[it]) }
    if (dayColumn < 0 || timeColumn == null) return emptyList()
    return (index + 1..index + MOST_ROWS)
        .asSequence()
        .takeWhile { lines.getOrNull(it)?.cells?.size == headings.cells.size }
        .mapNotNull { at ->
            val row = lines[at]
            val date = row.dates.singleOrNull { it.range.first in row.cells[dayColumn] } ?: return@mapNotNull null
            val cell = row.cells[timeColumn]
            val time = row.timeFrom(cell.first).takeUnless { ARRIVAL_TIME.containsMatchIn(row.folded.substring(cell)) }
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
    val date = heading.dates.singleOrNull()?.takeIf { OUTBOUND.containsMatchIn(heading.folded) } ?: return emptyList()
    val row =
        lines.getOrNull(index + 1)?.takeIf {
            it.cells.size > 1 &&
                BARE_TIME.matches(it.folded.substring(it.cells.first()))
        }
    val time = row?.timeFrom(0) ?: return emptyList()
    return listOfNotNull(lines.visit(Day(index, date, date.range), time, index..index + 1, context)).firstOfEachDay()
}

private fun List<Mention>.firstOfEachDay(): List<Mention> =
    distinctBy { it.days }.map { Mention(it.kind, it.days, it.time, it.words, earliest = true, leaves = true) }

/** The visit on [day] at [time], when the mail or the rows of the [block] speak of one. */
private fun List<DateLine>.visit(
    day: Day,
    time: EventTime,
    block: IntRange,
    context: SourceContext,
): Mention? {
    val line = get(day.at)
    val rows = (block.first - ROWS_AROUND..block.last + ROWS_AROUND).mapNotNull(::getOrNull)
    val days = possibleDays(day.date, context.arrived, DateKind.Event)
    if (days == null || !context.speaksOfAGathering(rows.joinToString(" ") { it.folded })) return null
    val words = line.quote(day.label, day.date.range, day.date.range.last + 1, follows = false)
    return Mention(DateKind.Event, days, time, words)
}

/**
 * The subject, the first lines or the rows name a visit, a trip or a show, and none of them speaks of
 * goods, a payment, a sign-in or a survey. An order or a sum is no visit's, but a ticket has both.
 */
private fun SourceContext.speaksOfAGathering(rows: String): Boolean {
    val said = "$subject ${words.opening} $rows"
    if (ANOTHER_MATTER.containsMatchIn(subject) || ANOTHER_MATTER.containsMatchIn(rows)) return false
    return SHOW_OR_TRIP.containsMatchIn(said) || (VISIT.containsMatchIn(said) && !ORDER_OR_SUM.containsMatchIn(said))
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

/** The time that stands at [from], after a colon or a word such as "from". */
private fun DateLine.timeFrom(from: Int): EventTime? {
    val gap = TIME_GAP.matchAt(folded, from)?.value.orEmpty()
    return timeAfter(from + gap.length - 1)
}

/** Whether nothing but a time and a word in brackets follows [date] in its cell. */
private fun DateLine.endsCell(date: WrittenDate): Boolean {
    val cell = cells.firstOrNull { date.range.first in it } ?: return false
    val end = timeAfter(date.range.last)?.end ?: (date.range.last + 1)
    return end > cell.last || CELL_END.matches(folded.substring(end, cell.last + 1))
}

private fun rank(label: String): Rank =
    when {
        DOORS.containsMatchIn(label) -> Rank.Doors
        START.containsMatchIn(label) -> Rank.Start
        else -> Rank.Time
    }

private const val REACH_LINES = 6
private const val ROWS_AROUND = 2
private const val MOST_ROWS = 8
private const val BETWEEN = " :|*-•>"

private const val DATES =
    """visit date|date of (?:your )?(?:visit|appointment)|appointment date|event date|besuchsdatum|""" +
        """termindatum|veranstaltungsdatum|date de la visite|date du rendez-vous|data della visita|""" +
        """data dell'appuntamento|date|datum|data|appointment|termin|rendez-vous|appuntamento"""
private const val STARTS = """start time|starts?|beginn|debut|heure de debut|inizio|ora di inizio"""
private const val TIMES = """appointment time|entry time|time|uhrzeit|zeit|heure|orario|ora"""
private const val DOOR_TIMES =
    """doors(?: open)?|admission|einlass|ouverture des portes|apertura (?:delle )?porte"""

private val DATE_LABEL = Regex("""^[ *•-]{0,3}($DATES)(?![\p{L}])""")
private val TIME_LABEL = Regex("""(?:^[ *•-]{0,3}|[,;|·(/] ?)($STARTS|$TIMES|$DOOR_TIMES)(?![\p{L}])""")
private val DATE_HEADING = Regex("""(?:$DATES):?""")
private val TIME_HEADING = Regex("""(?:$STARTS|$TIMES|$DOOR_TIMES):?""")
private val START = Regex("""^(?:$STARTS)""")
private val DOORS = Regex("""^(?:$DOOR_TIMES)""")

/** Separators and one weekday before the day. */
private val DAY_GAP = Regex("""[ :|,*=-]{0,4}(?:\p{L}{2,10}\.?,? )?""")
private val TIME_GAP = Regex("""[ :|=*-]{0,4}""")
private val CELL_END = Regex("""[ |.,)]{0,4}(?:\([^()]{1,25}\))?[ |.]{0,4}""")
private val ARRIVAL_TIME = Regex("""^(?:an|arr\.?|arrival|arrivee|arrivo) """)
private val BARE_TIME = Regex("""(?:ab )?\d{1,2}[:.h]\d\d(?: ?uhr)?""")
private val OUTBOUND =
    wholeWords(
        listOf("outbound", "outward", "hinflug", "hinfahrt", "hinreise", "aller", "andata", "departure", "départ"),
    )

/** Words that only a show or a journey prints. */
private val SHOW_OR_TRIP =
    wholeWords(
        listOf("tickets?", "seats?", "venue", "performance", "concert", "show time", "platform", "flight") +
            listOf("e-?tickets?", "konzert", "vorstellung", "aufführung", "sitzplatz\\p{L}{0,14}", "gleis") +
            listOf("veranstaltung", "flug", "fahrkarte", "billets?", "séance", "spectacle", "représentation") +
            listOf("voie", "bigliett[oi]", "spettacolo", "concerto", "binario", "volo"),
    )

private val VISIT =
    wholeWords(
        listOf("appointment", "reservation", "booking", "booked", "visit", "table", "trip", "class", "lesson") +
            listOf("\\p{L}{0,14}termin", "\\p{L}{0,14}buchung", "reservierung", "besuch", "tisch", "reise", "kurs") +
            listOf("rendez-vous", "réservation", "visite", "voyage", "cours", "séjour") +
            listOf("appuntamento", "prenotazione", "visita", "viaggio", "corso", "soggiorno", "tavolo"),
    )

private val ANOTHER_MATTER =
    wholeWords(
        listOf("invoice", "\\p{L}{0,14}rechnung", "facture", "fattura", "delivery", "\\p{L}{0,14}lieferung") +
            listOf("parcel", "paket", "colis", "pacco", "livraison", "consegna", "shipment", "sendung") +
            listOf("payment", "zahlung", "paiement", "pagamento", "sign-?in", "log-?in", "password", "passwort") +
            listOf("survey", "umfrage", "sondage", "sondaggio", "maintenance", "wartung\\p{L}{0,14}", "manutenzione") +
            listOf("book now", "register now", "jetzt anmelden", "jetzt buchen", "réservez vite", "prenota ora") +
            // A numbered ticket is a support case.
            listOf("ticket ?#?[0-9]{2,}", "support", "incident", "helpdesk"),
    )

private val ORDER_OR_SUM =
    wholeWords(
        listOf("order", "bestellung", "commande", "ordine", "total", "amount", "betrag", "summe", "montant") +
            listOf("importo", "totale", "account", "konto"),
    )
