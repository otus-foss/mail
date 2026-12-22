package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/** The labels of a block's day and times, and what a mail that prints one speaks of. All folded. */
internal object BlockWords {
    private const val LEAVING = """departure|departs?|abfahrt|depart|partenza|sailing"""
    private const val STARTS =
        """start time|starts?|beginn|debut|heure de debut|inizio|ora di inizio|anpfiff|kick-off|""" +
            """coup d'envoi|calcio d'inizio|first session|$LEAVING"""
    private const val DATES =
        """visit date|date of (?:your )?(?:visit|appointment)|appointment date|event date|date of travel|""" +
            """travel date|besuchsdatum|termindatum|veranstaltungsdatum|reisedatum|date de la visite|""" +
            """date du rendez-vous|date du voyage|data della visita|data dell'appuntamento|data del viaggio|""" +
            """date|datum|data|appointment|termin|rendez-vous|appuntamento|when|wann|quand|quando|$STARTS"""
    private const val TRIP_ENDS =
        """pick-?up|drop-?off|collection|return|check-?in|check-?out|departure|arrival|outbound|abholung|""" +
            """ubernahme|anmietung|ruckgabe|abgabe|anreise|abreise|abfahrt|ankunft|hinflug|ruckflug|hinfahrt|""" +
            """ruckfahrt|depart|arrivee|retour|aller|prise en charge|restitution|partenza|arrivo|ritiro|""" +
            """riconsegna|restituzione|andata|ritorno"""
    private const val TIMES = """appointment time|entry time|time|uhrzeit|zeit|heure|orario|ora"""
    private const val DOOR_TIMES =
        """doors(?: open)?|admission|einlass|ouverture des portes|apertura (?:delle )?porte"""

    /** A label opens a cell, and a time's label may also follow a comma. */
    val dateLabel = Regex("""^[ *•-]{0,3}($DATES)(?![\p{L}])""")
    val timeLabel = Regex("""(?:^[ *•-]{0,3}|[,;|·(/] ?)($STARTS|$TIMES|$DOOR_TIMES)(?![\p{L}])""")
    val dateHeading = Regex("""(?:$DATES):?""")
    val timeHeading = Regex("""(?:$STARTS|$TIMES|$DOOR_TIMES):?""")
    val start = Regex("""^(?:$STARTS)""")
    val leaving = Regex(LEAVING)
    val tripEnd = Regex("""(?:$TRIP_ENDS):?""")
    val doors = Regex("""^(?:$DOOR_TIMES)""")
    val arrivalTime = Regex("""^(?:an|arr\.?|arrival|arrivee|arrivo) """)
    val bareTime = Regex("""(?:ab )?\d{1,2}[:.h]\d\d(?: ?(?:uhr|am|pm))?""")
    val homeward = Regex("""(?:return|retour|ruckflug|ruckfahrt|ruckreise|ritorno|inbound):?""")
    val outbound =
        wholeWords(
            listOf("outbound", "outward", "hinflug", "hinfahrt", "hinreise", "aller", "andata") +
                listOf("departure", "départ"),
        )

    /** Words that only a show or a journey prints. */
    val showOrTrip =
        wholeWords(
            listOf("tickets?", "seats?", "venue", "performance", "concert", "show time", "platform", "flight") +
                listOf("e-?tickets?", "konzert", "vorstellung", "aufführung", "sitzplatz\\p{L}{0,14}", "gleis") +
                listOf("veranstaltung", "flug", "fahrkarte", "billett", "plätze", "tribüne", "billets?") +
                listOf("séance", "spectacle", "représentation", "voie", "bigliett[oi]", "spettacolo", "concerto") +
                listOf("binario", "volo", "platea", "posti", "departure", "abfahrt", "départ", "partenza") +
                listOf("sailing", "ferry"),
        )

    val visit =
        wholeWords(
            listOf("appointment", "reservation", "booking", "booked", "visit", "table", "trip", "class", "lesson") +
                listOf("\\p{L}{0,14}termin", "\\p{L}{0,14}buchung", "reservierung", "besuch", "tisch", "reise") +
                listOf("kurs", "rendez-vous", "réservation", "visite", "voyage", "cours", "séjour") +
                listOf("appuntamento", "prenotazione", "visita", "viaggio", "corso", "soggiorno", "tavolo"),
        )

    val anotherMatter =
        wholeWords(
            listOf("invoice", "\\p{L}{0,14}rechnung", "facture", "fattura", "delivery", "\\p{L}{0,14}lieferung") +
                listOf("parcel", "paket", "colis", "pacco", "livraison", "consegna", "shipment", "sendung") +
                listOf("payment", "zahlung", "paiement", "pagamento", "sign-?in", "log-?in", "password") +
                listOf("passwort", "survey", "umfrage", "sondage", "sondaggio", "maintenance") +
                listOf("wartung\\p{L}{0,14}", "manutenzione", "book now", "register now", "jetzt anmelden") +
                listOf("jetzt buchen", "réservez vite", "prenota ora") +
                // A numbered ticket is a support case.
                listOf("ticket ?#?[0-9]{2,}", "support", "incident", "helpdesk"),
        )

    val orderOrSum =
        wholeWords(
            listOf("order", "bestellung", "commande", "ordine", "total", "amount", "betrag", "summe", "montant") +
                listOf("importo", "totale", "account", "konto"),
        )
}
