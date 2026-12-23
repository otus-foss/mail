package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.overlappingWords
import com.otusfoss.mail.core.text.wholeWords

/*
 * The labels of the days of a stay or a trip, which form one group whose earliest day is the date.
 * A return is no start, so no label of one is here.
 */

/** They name a trip or a stay themselves. */
private val OWN_TRIP =
    listOf("check-in", "check in", "check-in date", "check in date", "abflug", "abfahrt", "hinflug") +
        listOf("hinfahrt", "hinreise", "check-out", "check-out date")

private val LEAVING =
    listOf("departure", "departing", "departs", "outbound", "outward", "outward journey", "départ", "aller") +
        listOf("andata", "partenza")
private val ARRIVING = listOf("arrival", "arriving", "anreise", "ankunft", "arrivée", "arrivo", "abreise")

/** Labels that say "date" themselves. */
private val LEAVING_DATES = listOf("departure date", "date de départ", "data di partenza")
private val ARRIVING_DATES = listOf("arrival date", "date d'arrivée", "data di arrivo")

/** Parcels are picked up too, so these need a mail about a car. */
private val FETCHING = listOf("pick-up", "pick-up date", "pickup", "abholung", "prise en charge", "ritiro")

private val LABELS =
    overlappingWords(OWN_TRIP + LEAVING + ARRIVING + LEAVING_DATES + ARRIVING_DATES + FETCHING)

/**
 * A colleague leaves and new stock arrives, so with a colon these need a mail about a trip, or a
 * second label.
 */
private val NEEDS_TRIP = (LEAVING + ARRIVING).folded()
private val NEEDS_CAR = FETCHING.folded()

/** The labels whose time counts when a trip leaves and arrives on one day. */
private val LEAVES =
    (LEAVING + LEAVING_DATES + FETCHING + listOf("check-in", "check in", "check-in date", "check in date")).folded() +
        listOf("abflug", "abfahrt", "hinflug", "hinfahrt", "hinreise")

/** Headings that a mail about a colleague or new stock prints too. */
private val TRIP_HEADINGS = setOf("departing", "departs", "arriving")

/** A line of its own that heads the date under it. */
private val HEADINGS =
    setOf("check-in", "arrival", "arrivee", "arrivo", "departure", "outbound", "outbound flight") +
        setOf("outward journey", "abflug", "hinflug", "hinfahrt", "aller", "andata")

private fun List<String>.folded(): Set<String> = map { it.folded() }.toSet()

/**
 * The stay or trip labels on this line: one with a colon, one that is a table's cell, or one that
 * opens its line and leads to the date with a small word, as "Hinfahrt am" does. Not the day online
 * check-in opens.
 */
internal fun DateLine.travelCues(): List<Cue> =
    places(LABELS)
        .filterNot { folded.substring(0, it.first).endsWith("online ") }
        .mapNotNull { range ->
            val cell = isCell(range)
            // A row that goes on past its time may be a colleague's leaving, so it still needs a trip.
            val labelled = cell || opensRowOfATrip(range) || (hasColonAfter(range) && opensPlainly(range))
            travelCue(range, folded.substring(range), cell).takeIf { labelled }
        }

/** "Outbound Fri 5 March 2027 08:15 Portsmouth to Caen": the cells of one row of a booking. */
private fun DateLine.opensRowOfATrip(label: IntRange): Boolean {
    val date = dates.firstOrNull { it.range.first > label.last } ?: return false
    return folded.substring(0, label.first).isBlank() &&
        folded.substring(label.last + 1, date.range.first).isBlank() &&
        (timeAfter(date.range.last) ?: legTime(date)) != null
}

internal fun travelHeading(
    said: String,
    range: IntRange,
): Cue? =
    travelCue(range, said, cell = said !in TRIP_HEADINGS)
        .takeIf { said in HEADINGS || said in TRIP_HEADINGS }

/** A table's [cell] or a heading with its date is a clear statement of its own. */
private fun travelCue(
    range: IntRange,
    label: String,
    cell: Boolean,
): Cue {
    val need =
        when {
            label in NEEDS_CAR -> Need.Car
            label in NEEDS_TRIP && !cell -> Need.Trip
            else -> Need.Nothing
        }
    return Cue(DateKind.Event, range, need, stay = true, leaves = label in LEAVES)
}

/** How many different lines of a mail carry one of these labels. */
internal fun travelLabelLines(lines: List<DateLine>): Int = lines.count { LABELS.containsMatchIn(it.folded) }

/** Whether parcels or orders are spoken of, whose arrival is no stay's. An order of a ticket is none. */
internal fun speaksOfParcels(
    words: String,
    ticketed: Boolean = false,
): Boolean = PARCELS.containsMatchIn(words) || (!ticketed && ORDERS.containsMatchIn(words))

/** A parcel's delivery, and not the handing in that "Consegna elaborati entro" asks of the reader. */
internal const val CONSEGNA = "consegna(?!(?: (?!prevista|stimata|garantita)\\p{L}{1,14})? entro)"

private val PARCELS =
    wholeWords(
        listOf("parcel", "package", "delivery", "shipment", "paket", "lieferung", "sendung", "livraison", "colis") +
            listOf(CONSEGNA, "pacco", "spedizione"),
    )
internal val ORDERS = wholeWords(listOf("order", "bestellung", "commande", "ordine"))

/**
 * A station, a time or both may stand between a trip's label and its date: "Departs: 09:30, Saturday".
 * So may both ends of a leg, "Rosscarrow to Cherville", unless the mail is an [advert] for it.
 */
internal fun DateLine.namesStationOrTime(
    cue: Cue,
    date: WrittenDate,
    advert: Boolean,
): Boolean {
    val from = cue.range.last + 1
    return cue.stay &&
        date.range.first - from in 0..LONGEST_STOP &&
        hasColonAfter(cue.range) &&
        STOP.matchEntire(text.substring(from, date.range.first))?.let { it.groups[1] == null || !advert } == true
}

/** The time after [date], or for a trip's label the one that stands before it. */
internal fun DateLine.timeOf(
    date: WrittenDate,
    cue: Cue,
): EventTime? =
    cue.time
        ?: timeAfter(date.range.last)
        ?: timeAfterList(date).takeIf { date.inTurn }
        ?: (timeBetween(cue.range, date) ?: legTime(date) ?: timeOfLeaving(date)).takeIf { cue.stay }

/** "Departs: 09:30, Saturday": the time that stands between the label and its date. */
private fun DateLine.timeBetween(
    label: IntRange,
    date: WrittenDate,
): EventTime? {
    val digit = (label.last + 1 until date.range.first).firstOrNull { folded[it].isDigit() } ?: return null
    return timeAfter(digit - 1)?.takeIf { it.end <= date.range.first }
}

/** "Monday 2 August, departs 09:00". */
private fun DateLine.timeOfLeaving(date: WrittenDate): EventTime? =
    LEAVES_AT.matchAt(folded, date.range.last + 1)?.let { timeAfter(it.range.last, labelled = true) }

private val LEAVES_AT =
    Regex(""",? (?:departs?|departure|leaves|dep\.?|abfahrt|abflug|depart|partenza)(?: at| um| a| alle)? ?:? ?(?=\d)""")

private const val LONGEST_STOP = 60
private const val WORD = """\p{Lu}[\p{L}.'-]{0,20}"""
private const val PLACE = """$WORD(?: $WORD){0,3}"""
private val STOP =
    Regex(
        """(?: ?:)? ?(?:\d{1,2}[:.h]\d\d(?: ?(?:[AaPp][Mm]|Uhr|h))?,? )?""" +
            """(?:$PLACE( (?:to|nach|vers|per|->|→|-|–) $PLACE)?,? )?(?:\p{L}{2,10},? )?""",
    )
