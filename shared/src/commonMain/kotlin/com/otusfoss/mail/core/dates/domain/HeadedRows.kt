package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.overlappingWords
import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate

/*
 * A table's row of headings over its rows of values. A mail's text joins the cells of a row by one
 * space, in HTML and in columns of plain text alike, so the dates of a row are read under the
 * headings of dates in their order.
 */

/** A heading of dates: its words, and whether it only says which day something was written. */
private class Column(
    val label: String,
    val silent: Boolean,
    val travels: Boolean,
)

/** What the rows under the headings at [index] say, each date as a "label: value" line of its own. */
internal fun headedRows(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val headed = lines.getOrNull(index + 1)?.isRowOfValues() == true
    val columns = if (headed) lines[index].dateColumns() else emptyList()
    if (columns.isEmpty()) return emptyList()
    return (index + 1..index + MOST_ROWS)
        .asSequence()
        .mapNotNull(lines::getOrNull)
        .takeWhile { it.isRowOfValues() }
        .filterNot { SETTLED_ROW.containsMatchIn(it.folded) }
        .flatMap { it.under(columns) }
        .toList()
        .flatMap { (column, value) -> value.read(column, context.under(lines[index])) }
        .ofOneKind(context.arrived)
}

/** The headings of dates on this line, when the line is a row of a table's headings. */
private fun DateLine.dateColumns(): List<Column> {
    if (!isRowOfHeadings()) return emptyList()
    var end = -1
    val places =
        places(HEADINGS_OF_DATES)
            .sortedWith(compareBy<IntRange> { it.first }.thenByDescending { it.last })
            .filter { range -> (range.first > end).also { if (it) end = range.last } }
    val columns = places.map { column(text.substring(it), folded.substring(it)) }
    // One heading with nothing beside it is a label over its value, which is read as one.
    val alone = places.size == 1 && folded.trim().length == places.single().count()
    return columns.takeUnless { alone || columns.all { it.silent } }.orEmpty()
}

private fun column(
    label: String,
    said: String,
): Column = Column(label, said in SILENT, said in TRAVEL)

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

/** A row whose status says that nothing is left of it: "Paid", "storniert". */
private val SETTLED_ROW =
    wholeWords(
        listOf("paid", "settled", "refunded", "credited", "cancell?ed", "bezahlt", "beglichen", "storniert") +
            listOf("payée?", "réglée?", "annulée?", "remboursée?", "pagat[oa]", "saldat[oa]", "annullat[oa]"),
    )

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

private const val ENDS_A_SENTENCE = ".!?:"
private const val LONGEST_HEADINGS = 100
private const val MOST_HEADING_WORDS = 16
private const val LONGEST_ROW = 160
private const val MOST_ROWS = 8
