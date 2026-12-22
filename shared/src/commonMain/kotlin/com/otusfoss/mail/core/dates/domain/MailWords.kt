package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/** What a whole mail speaks of, which decides what its labels and verbs can mean. Each is read once. */
internal class MailWords(
    lines: List<DateLine> = emptyList(),
) {
    private val whole by lazy { lines.joinToString(" ") { it.folded } }

    /** The first lines, a heading among them. */
    val opening by lazy { lines.take(OPENING_LINES).joinToString(" ") { it.folded } }

    /** Sign-ins and payments are reported with "When:" too. */
    val alerts by lazy { ALERTS.containsMatchIn(whole) }

    /** What is sent back to a shop is no deadline. */
    val order by lazy { ORDER.containsMatchIn(whole) }

    /** A ticket, a train or a flight, which an "order" for one is no parcel. */
    val ticketed by lazy { TICKETS.containsMatchIn(whole) }

    /** A seat with its number, which only somebody who has one is told. */
    val seated by lazy { SEATS.containsMatchIn(whole) }

    /** Money the reader lent to a bank: the day it falls due, it comes back. */
    val deposit by lazy { DEPOSIT.containsMatchIn(whole) }

    val car by lazy { CAR.containsMatchIn(whole) }

    val trip by lazy { TRIP.containsMatchIn(whole) || travelLabelLines(lines) > 1 }

    /** A library prints "Due date:" once for each book. */
    val lends by lazy { LENDS.containsMatchIn(whole) }

    val pregnancy by lazy { PREGNANCY.containsMatchIn(whole) }

    /** An account or an app, one of which a trial is of. */
    val account by lazy { ACCOUNT.containsMatchIn(whole) }
}

private const val OPENING_LINES = 3

private val ALERTS =
    wholeWords(
        listOf("sign-?in", "log-?in", "logged in", "password", "payment", "card", "transaction") +
            listOf("(?:new|unknown|unrecognised|unrecognized) device", "neue[ns]? gerät", "unbekannte[ns]? gerät") +
            listOf("nouvel appareil", "appareil inconnu", "nuovo dispositivo", "dispositivo sconosciuto") +
            listOf("anmeldeversuch", "passwort", "zahlung", "karte", "transaktion", "connexion") +
            listOf("mot de passe", "paiement", "carte", "accesso", "pagamento", "carta"),
    )
private val ORDER =
    wholeWords(
        listOf("(?:your|my) order", "order (?:number|no\\.?|#)", "\\p{L}{0,12}bestellung", "commande", "ordine"),
    )
private val TICKETS =
    wholeWords(
        listOf("tickets?", "e-tickets?", "e-billets?", "billets?", "biglietti?", "fahrkarten?", "eintrittskarten?") +
            listOf("seats?", "sitzpl(?:atz|ätze)", "parkett", "abendkasse", "trains?", "tgv", "treno", "flights?") +
            listOf("\\p{L}{0,8}flug", "vols?", "volo", "reihe \\d{1,3}", "row [a-z0-9]{1,3}", "fila \\d{1,3}"),
    )
private val SEATS =
    wholeWords(
        listOf("seats? \\d{1,4}", "row [a-z0-9]{1,3},? seats?", "reihe \\d{1,3}", "pl(?:atz|ätze) \\d{1,4}") +
            listOf("rang \\d{1,3}", "places? (?:n° ?)?\\d{1,4}", "fila \\d{1,3}", "posti? \\d{1,4}"),
    )
private val DEPOSIT =
    wholeWords(
        listOf("term deposit", "fixed deposit", "certificate of deposit", "festgeld\\p{L}{0,8}", "termingeld") +
            listOf("kassenobligation", "dépôt à terme", "deposito vincolato", "conto deposito"),
    )
private val CAR =
    wholeWords(
        listOf(
            "cars?",
            "vehicle",
            "car hire",
            "rental",
            "\\p{L}{0,12}mietwagen\\p{L}{0,12}",
            "fahrzeug",
            "auto",
            "voiture",
        ) +
            listOf("véhicule", "noleggio", "veicolo"),
    )
private val TRIP =
    wholeWords(
        listOf("flights?", "\\p{L}{0,8}flug", "vol", "volo", "trains?", "\\p{L}{0,8}zug", "treno", "ferry", "fähre") +
            listOf("hotel", "rooms?", "zimmer", "chambre", "camera", "stay", "nights?", "aufenthalt", "séjour") +
            listOf("soggiorno", "nächte", "nuits", "notti", "booking", "\\p{L}{0,12}buchung", "réservation") +
            listOf("prenotazione", "travel", "\\p{L}{0,8}reise", "voyage", "viaggio", "airport", "passenger"),
    )
private val LENDS =
    wholeWords(
        listOf("loans?", "borrowed", "librar(?:y|ies)", "ausgeliehen", "ausleihe", "\\p{L}{0,12}bibliothek") +
            listOf("emprunts?", "empruntée?s?", "médiathèque", "prestito", "biblioteca"),
    )
private val PREGNANCY =
    wholeWords(
        listOf("baby", "pregnan(?:t|cy)", "midwife", "geburtstermin", "schwanger\\p{L}{0,8}", "hebamme") +
            listOf("grossesse", "sage-femme", "gravidanza", "ostetrica"),
    )
private val ACCOUNT =
    wholeWords(listOf("account", "app", "konto", "compte", "application", "abbonamento"))
