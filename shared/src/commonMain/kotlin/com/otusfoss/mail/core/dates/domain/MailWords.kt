package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/** What a whole mail speaks of, which decides what its labels and verbs can mean. Each is read once. */
internal class MailWords(
    lines: List<DateLine> = emptyList(),
) {
    private val whole by lazy { lines.joinToString(" ") { it.folded } }

    /** Sign-ins and payments are reported with "When:" too. */
    val alerts by lazy { ALERTS.containsMatchIn(whole) }

    /** What is sent back to a shop is no deadline. */
    val order by lazy { ORDER.containsMatchIn(whole) }

    val car by lazy { CAR.containsMatchIn(whole) }

    val trip by lazy { TRIP.containsMatchIn(whole) || travelLabelLines(lines) > 1 }

    /** A library prints "Due date:" once for each book. */
    val lends by lazy { LENDS.containsMatchIn(whole) }

    val pregnancy by lazy { PREGNANCY.containsMatchIn(whole) }

    /** An account or an app, one of which a trial is of. */
    val account by lazy { ACCOUNT.containsMatchIn(whole) }
}

private val ALERTS =
    wholeWords(
        listOf("sign-?in", "log-?in", "logged in", "device", "password", "payment", "card", "transaction") +
            listOf("anmeldeversuch", "gerät", "passwort", "zahlung", "karte", "transaktion", "connexion") +
            listOf("appareil", "mot de passe", "paiement", "carte", "accesso", "dispositivo", "pagamento", "carta"),
    )
private val ORDER =
    wholeWords(
        listOf("(?:your|my) order", "order (?:number|no\\.?|#)", "\\p{L}{0,12}bestellung", "commande", "ordine"),
    )
private val CAR =
    wholeWords(
        listOf("cars?", "vehicle", "car hire", "rental", "mietwagen", "fahrzeug", "auto", "voiture") +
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
