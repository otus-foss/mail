package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.overlappingWords

/** A heading of dates: its words, and whether it names a day that asks nothing of the reader. */
internal class DateColumn(
    val label: String,
    val silent: Boolean,
    val travels: Boolean,
    /** Where it stands among the cells of the headings. */
    val place: Int = 0,
    /** Whether it holds the day that takes another's place: "New due date". */
    val replaces: Boolean = false,
    /** Whether the whole heading is "Date", so its day is that of the row and of no paper or return. */
    val isTheRowsDay: Boolean = false,
)

/** Where headings of dates stand in this folded text, the longer of two that overlap. */
internal fun String.headingsOfDates(): List<IntRange> {
    var end = -1
    return HEADINGS_OF_DATES
        .findAll(this)
        .map { match -> match.range.first until match.range.first + match.groupValues[1].length }
        .sortedWith(compareBy<IntRange> { it.first }.thenByDescending { it.last })
        .filter { range -> (range.first > end).also { if (it) end = range.last } }
        .toList()
}

internal fun column(
    label: String,
    said: String,
    place: Int = 0,
    replaces: Boolean = false,
    heading: String = said,
): DateColumn =
    DateColumn(label, said in SILENT, said in TRAVEL, place, replaces, heading.trim(' ', ':') in PLAIN_DAY_HEADINGS)

private val TRAVEL_HEADINGS =
    listOf("check-in", "check in", "departure", "departure date", "départ", "date de départ", "partenza") +
        listOf("data di partenza", "abflug", "abfahrt", "hinflug", "hinfahrt", "arrival", "anreise", "arrivée") +
        listOf("arrivo", "andata", "aller", "check-out", "checkout", "ankunft") +
        listOf("outbound", "outward", "outward journey")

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
        listOf("à rendre le", "à rendre avant le", "à retourner le", "due back", "zurückzugeben bis") +
        listOf("da restituire entro") +
        listOf("anmeldeschluss", "abgabefrist", "abgabetermin", "einsendeschluss", "zahlungsziel", "rückgabe bis") +
        listOf("date limite d'inscription", "date limite de réponse", "termine ultimo", "respond by", "reply by") +
        listOf("rsvp by", "return by", "submission deadline")

private val PLAIN_DAY_HEADINGS = setOf("date", "datum", "data")

/** Headings of days that ask nothing: when a paper was written, and when something ends. */
private val SILENT_HEADINGS =
    PLAIN_DAY_HEADINGS.toList() +
        listOf("invoice date", "issue date", "order date", "booking date", "rechnungsdatum") +
        listOf("bestelldatum", "buchungsdatum", "date de facture", "date d'émission", "date de commande") +
        listOf("data fattura", "data di emissione", "data ordine", "return", "return date", "retour") +
        listOf("date de retour", "ritorno", "data di ritorno", "rückflug", "rückfahrt", "rückreise", "end date") +
        listOf("abreise")

private val HEADINGS_OF_DATES = overlappingWords(TRAVEL_HEADINGS + OTHER_HEADINGS + SILENT_HEADINGS)
private val SILENT = SILENT_HEADINGS.map { it.folded() }.toSet()
private val TRAVEL = TRAVEL_HEADINGS.map { it.folded() }.toSet()
