package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.overlappingWords
import com.otusfoss.mail.core.text.wholeWords

/** Labels that name a visit's day, whose value follows. */
private val DATE_LABELS =
    overlappingWords(
        listOf("appointment date", "reservation date", "travel date", "date of travel", "event date") +
            listOf("reisedatum", "reisetermin", "veranstaltungsdatum", "date du rendez-vous", "date de voyage") +
            listOf("date du voyage", "data dell'appuntamento", "data del viaggio", "visit date", "date of visit") +
            listOf("besuchsdatum", "date de la visite", "data della visita"),
    )

/** Labels of the days of a stay or a trip. The earliest of them is the date. */
private val STAY_DATES =
    overlappingWords(
        listOf("arrival date", "departure date", "date d'arrivée", "date de départ") +
            listOf("data di arrivo", "data di partenza"),
    )
private val STAY_WORDS =
    overlappingWords(
        listOf("arrival", "arriving", "departure", "departing", "check-in", "check-out", "anreise", "abreise") +
            listOf("arrivée", "départ", "arrivo", "partenza"),
    )

private val WITH_COLON =
    overlappingWords(listOf("appointment", "$NOT_A_VISIT\\p{L}{0,20}termin", "rendez-vous", "appuntamento"))

/** What a table's cell may say before a date, without a colon. */
private val CELLS =
    overlappingWords(
        listOf("appointment", "your appointment", "termin", "ihr termin", "rendez-vous", "appuntamento") +
            listOf("check-in", "arrival", "arrivée", "arrivo"),
    )

/** A line of its own that heads the date under it. */
private val HEADINGS =
    setOf("termin", "ihr termin", "appointment", "your appointment", "rendez-vous", "votre rendez-vous") +
        setOf("appuntamento")
private val STAY_HEADINGS = setOf("check-in", "arrival", "arrivee", "arrivo")

/** The phrases on this line that an appointment's or a booking's day may follow. */
internal fun DateLine.eventCues(): List<Cue> =
    bookingCues() +
        cues(DateKind.Event, DATE_LABELS) +
        cues(DateKind.Event, STAY_DATES).map { it.copy(stay = true) } +
        places(WITH_COLON).filter { hasColonAfter(it) && opensPlainly(it) }.map { Cue(DateKind.Event, it) } +
        places(STAY_WORDS).filter(::labelsStay).map { Cue(DateKind.Event, it, stay = true) } +
        places(CELLS).filter(::isCell).map { Cue(DateKind.Event, it, stay = isStayWord(it)) }

/** The cue of this line when all it says is a heading for the date under it. */
internal fun DateLine.headingCues(): List<Cue> {
    val said = folded.trim(' ', ':')
    val stay = said in STAY_HEADINGS
    if (!stay && said !in HEADINGS) return emptyList()
    val from = folded.indexOf(said)
    return listOf(Cue(DateKind.Event, from until from + said.length, stay = stay))
}

/** "Arrival:", and not the day online check-in opens. "Anreise" may open its line without a colon. */
private fun DateLine.labelsStay(range: IntRange): Boolean {
    val colon = hasColonAfter(range) && opensPlainly(range) && !folded.substring(0, range.first).endsWith("online ")
    return colon || (folded.substring(range) == "anreise" && isLabel(range))
}

private fun DateLine.isStayWord(range: IntRange): Boolean = folded.substring(range) in STAY_HEADINGS

/** Whether parcels or orders are spoken of, whose arrival is no stay's. */
internal fun speaksOfParcels(words: String): Boolean = PARCELS.containsMatchIn(words)

private val PARCELS =
    wholeWords(
        listOf("parcel", "package", "delivery", "shipment", "order", "paket", "lieferung", "sendung") +
            listOf("bestellung", "livraison", "colis", "commande", "consegna", "pacco", "ordine", "spedizione"),
    )
