package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.overlappingWords
import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate

/*
 * A table's row of headings over its rows of values. Where the cells are known, the value under a
 * heading is the one in its column. Where they are not, as when a mail's text joins them by one
 * space, the dates of a row are read under the headings of dates in their order.
 */

/** A heading of dates: its words, and whether it only says which day something was written. */
private class Column(
    val label: String,
    val silent: Boolean,
    val travels: Boolean,
    /** Where it stands among the cells of the headings. */
    val place: Int = 0,
    /** Whether it holds the day that takes another's place: "New due date". */
    val replaces: Boolean = false,
)

/** What the rows under the headings at [index] say, each date as a "label: value" line of its own. */
internal fun headedRows(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val headings = lines[index]
    if (!headings.isRowOfHeadings()) return emptyList()
    val rows = (index + 1..index + MOST_ROWS).asSequence().mapNotNull(lines::getOrNull)
    val values = if (headings.cells.size > 1) headings.byPlace(rows) else headings.inOrder(rows)
    return values
        .toList()
        .flatMap { (column, value) -> value.read(column, context.under(headings)) }
        .ofOneKind(context.arrived)
}

/**
 * Each date that stands in a column of dates. A row with more or fewer cells than the headings ends
 * the table, since nothing tells which heading a value of it stands under.
 */
private fun DateLine.byPlace(rows: Sequence<DateLine>): Sequence<Pair<Column, DateLine>> {
    val columns = columnsByPlace()
    val status = cells.indexOfFirst { STATUS_HEADING.matches(folded.substring(it)) }
    return rows
        .takeWhile { it.cells.size == cells.size && it.text.length <= LONGEST_ROW }
        .filterNot { it.isSettledRow(status) }
        .flatMap { row ->
            columns
                .filterNot { it.silent }
                .mapNotNull { column -> row.under(column)?.let { column to it } }
                .ifEmpty { listOfNotNull(row.timedTrip(columns)) }
        }
}

private fun DateLine.columnsByPlace(): List<Column> {
    val columns =
        cells.mapIndexedNotNull { place, cell ->
            val words = folded.substring(cell)
            words
                .headingsOfDates()
                .maxByOrNull { it.count() }
                ?.let {
                    column(
                        text.substring(cell).substring(it),
                        words.substring(it),
                        place,
                        NEW.containsMatchIn(words),
                    )
                }
        }
    val replaced = columns.filter { it.replaces }.map { it.label.folded() }.toSet()
    return columns.filterNot { !it.replaces && it.label.folded() in replaced }
}

/** The heading of [column] over the one date in its cell of this row. */
private fun DateLine.under(column: Column): DateLine? {
    val date = dateIn(column) ?: return null
    return DateLine("${column.label}: ${text.substring(date.range.first, cells[column.place].last + 1)}")
}

private fun DateLine.dateIn(column: Column): WrittenDate? = dates.singleOrNull { it.range.first in cells[column.place] }

/**
 * A trip's row may name its day in a column of its own and only a time under "Departure". The first
 * such time is the one to leave at.
 */
private fun DateLine.timedTrip(columns: List<Column>): Pair<Column, DateLine>? {
    val day = columns.filter { it.silent }.firstNotNullOfOrNull { dateIn(it) } ?: return null
    return columns
        .filter { it.travels }
        .firstOrNull { OPENS_WITH_TIME.containsMatchIn(folded.substring(cells[it.place])) }
        ?.let { it to DateLine("${it.label}: ${text.substring(day.range)} ${text.substring(cells[it.place])}") }
}

private fun DateLine.inOrder(rows: Sequence<DateLine>): Sequence<Pair<Column, DateLine>> {
    val columns = dateColumns()
    if (columns.isEmpty()) return emptySequence()
    return rows
        .takeWhile { it.isRowOfValues() }
        .filterNot { it.isSettledRow() }
        .flatMap { it.under(columns) }
}

/** The headings of dates on this line, in their order. */
private fun DateLine.dateColumns(): List<Column> {
    val places = folded.headingsOfDates()
    val columns = places.map { column(text.substring(it), folded.substring(it)) }
    // One heading with nothing beside it is a label over its value, which is read as one.
    val alone = places.size == 1 && folded.trim().length == places.single().count()
    return columns.takeUnless { alone || columns.all { it.silent } }.orEmpty()
}

/** Where headings of dates stand in this folded text, the longer of two that overlap. */
private fun String.headingsOfDates(): List<IntRange> {
    var end = -1
    return HEADINGS_OF_DATES
        .findAll(this)
        .map { match -> match.range.first until match.range.first + match.groupValues[1].length }
        .sortedWith(compareBy<IntRange> { it.first }.thenByDescending { it.last })
        .filter { range -> (range.first > end).also { if (it) end = range.last } }
        .toList()
}

private fun column(
    label: String,
    said: String,
    place: Int = 0,
    replaces: Boolean = false,
): Column = Column(label, said in SILENT, said in TRAVEL, place, replaces)

private fun DateLine.isRowOfHeadings(): Boolean =
    dates.isEmpty() &&
        text.length <= LONGEST_HEADINGS &&
        text.first().isUpperCase() &&
        text.last() !in ENDS_A_SENTENCE &&
        text.count { it == ' ' } < MOST_HEADING_WORDS &&
        text.none { it.isDigit() }

private fun DateLine.isRowOfValues(): Boolean =
    dates.isNotEmpty() && text.length <= LONGEST_ROW && text.last() !in ENDS_A_SENTENCE

/**
 * Each date of this row with the heading it stands under, as a line that says both. With one date
 * under more headings, only a trip's headings can say whose it is beside a plain "Date".
 */
private fun DateLine.under(columns: List<Column>): List<Pair<Column, DateLine>> {
    if (dates.size == columns.size) return columns.mapIndexed { place, column -> column to cell(column, place) }
    val told = columns.filterNot { it.silent }
    val clear = dates.size == 1 && (told.size == columns.size || told.all { it.travels })
    return if (clear) told.map { it to cell(it, 0) } else emptyList()
}

/** The heading over the date at [place], and what the row says from that date to the next. */
private fun DateLine.cell(
    column: Column,
    place: Int,
): DateLine {
    val until = dates.getOrNull(place + 1)?.range?.first ?: text.length
    return DateLine("${column.label}: ${text.substring(dates[place].range.first, until).trim()}")
}

private fun DateLine.read(
    column: Column,
    context: SourceContext,
): List<Mention> =
    if (column.silent || dates.isEmpty()) {
        emptyList()
    } else {
        mentionsOf(0, cuesBefore().filter { it.range.last < column.label.length }, emptyList(), context)
    }

/** Rows of one kind: of bills and renewals the earliest day that is not past speaks. */
private fun List<Mention>.ofOneKind(arrived: LocalDate): List<Mention> =
    when {
        map { it.kind }.distinct().size > 1 -> {
            emptyList()
        }

        firstOrNull()?.kind == DateKind.Event -> {
            this
        }

        else -> {
            filter { mention -> mention.days.any { it >= arrived } }
                .map { Mention(it.kind, it.days, it.time, it.words, earliest = true) }
        }
    }

private val TRAVEL_HEADINGS =
    listOf("check-in", "check in", "departure", "departure date", "départ", "date de départ", "partenza") +
        listOf("data di partenza", "abflug", "abfahrt", "hinflug", "hinfahrt", "arrival", "anreise", "arrivée") +
        listOf("arrivo", "andata", "aller", "check-out", "checkout", "ankunft")

private val OTHER_HEADINGS =
    listOf("due", "due date", "payment due date", "payment due", "pay by", "fällig am", "fällig bis", "fälligkeit") +
        listOf("fälligkeitsdatum", "zahlbar bis", "zahlungsfrist", "échéance", "date d'échéance", "date limite") +
        listOf("date limite de paiement", "scadenza", "data di scadenza", "renewal date", "renews on", "renews") +
        listOf("next renewal", "next billing date", "next payment", "verlängerung am", "verlängerungsdatum") +
        listOf("nächste verlängerung", "nächste abbuchung", "date de renouvellement", "prochain renouvellement") +
        listOf("prochain prélèvement", "data di rinnovo", "rinnovo", "prossimo addebito", "trial ends") +
        listOf("appointment", "appointment date", "termin", "rendez-vous", "appuntamento", "event date") +
        listOf("deadline", "frist", "zahlungstermin", "testphase endet", "fin de l'essai", "fine prova") +
        listOf("visit date", "date of visit", "when", "wann", "quand", "quando") +
        listOf("anmeldeschluss", "abgabefrist", "abgabetermin", "einsendeschluss", "zahlungsziel", "rückgabe bis") +
        listOf("date limite d'inscription", "date limite de réponse", "termine ultimo", "respond by", "reply by") +
        listOf("rsvp by", "return by", "submission deadline")

/** Headings of days that ask nothing: when a paper was written, and when something ends. */
private val SILENT_HEADINGS =
    listOf("date", "datum", "data", "invoice date", "issue date", "order date", "booking date", "rechnungsdatum") +
        listOf("bestelldatum", "buchungsdatum", "date de facture", "date d'émission", "date de commande") +
        listOf("data fattura", "data di emissione", "data ordine", "return", "return date", "retour") +
        listOf("date de retour", "ritorno", "data di ritorno", "rückflug", "rückfahrt", "rückreise", "end date") +
        listOf("abreise")

private val HEADINGS_OF_DATES = overlappingWords(TRAVEL_HEADINGS + OTHER_HEADINGS + SILENT_HEADINGS)
private val SILENT = SILENT_HEADINGS.map { it.folded() }.toSet()
private val TRAVEL = TRAVEL_HEADINGS.map { it.folded() }.toSet()
private val NEW = wholeWords(listOf("new", "neue[rsn]?", "neu", "nouveau", "nouvelle", "nuov[oa]"))

private val OPENS_WITH_TIME = Regex("""^\d{1,2}(?::\d\d|h\d\d| ?uhr)""")

private const val ENDS_A_SENTENCE = ".!?:"
private const val LONGEST_HEADINGS = 100
private const val MOST_HEADING_WORDS = 16
private const val LONGEST_ROW = 160
private const val MOST_ROWS = 8
