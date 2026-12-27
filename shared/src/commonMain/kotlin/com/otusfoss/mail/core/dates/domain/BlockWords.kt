package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/** The labels of a block's day and times, and what a mail that prints one speaks of. All folded. */
internal object BlockWords {
    private const val LEAVING =
        """departure(?: time)?|departs?|abfahrt|abflug|abflugzeit|abfahrtszeit|abfahrtzeit|heure de depart|""" +
            """depart|decollage|ora di partenza|partenza|decollo|sailing"""
    private const val ANEW = """(?:(?:new|neue[rns]?|nouveau|nouvelle|nuov[oa]) )?"""
    private const val STARTS =
        """start time|starts?|beginn|debut|heure de debut|inizio|ora di inizio|anpfiff|kick-off|""" +
            """coup d'envoi|calcio d'inizio|first session|show|$LEAVING"""
    private const val DATES =
        """visit date|date of (?:your )?(?:visit|appointment)|appointment date|event date|date of travel|""" +
            """travel date|besuchsdatum|termindatum|veranstaltungsdatum|reisedatum|date de la visite|""" +
            """date du rendez-vous|date du voyage|data della visita|data dell'appuntamento|data del viaggio|""" +
            """date|datum|data|day|tag|jour|giorno|eintritt|appointment|termin|rendez-vous|appuntamento|""" +
            """when|wann|quand|quando|(?<=new )visit|(?<=neuer )besuch|(?<=nouvelle )visite|""" +
            """(?<=nuova )visita|$STARTS"""
    private const val TRIP_ENDS =
        """pick-?up|drop-?off|collection|return|check-?in|check-?out|departure|arrival|outbound|abholung|""" +
            """übernahme|anmietung|rückgabe|abgabe|anreise|abreise|abfahrt|ankunft|hinflug|rückflug|hinfahrt|""" +
            """rückfahrt|depart|arrivee|retour|aller|prise en charge|restitution|partenza|arrivo|ritiro|""" +
            """riconsegna|restituzione|andata|ritorno"""

    private const val NEAR_A_TIME = """[^:]{0,40}?\d{1,2}[:.h]\d\d"""

    // "Horaire" and "Arrival" only as a whole label: "Horaires d'ouverture" are the house's.
    private const val TIMES =
        """appointment time|entry time|time|uhrzeit|zeitfenster|zeit|heure de passage|heure de rendez-vous|""" +
            """heure|orario|ore|ora|""" +
            """treffpunkt|meeting point|meeting time|meet at|ritrovo|fascia oraria|creneau|plage horaire|""" +
            """ankunftszeit|ankunftsfenster|arrivee du technicien|""" +
            """(?:horaires?|arrival(?: window| time)?|passage|ab)(?= ?(?:[:|]|$))"""
    private const val SETTING_OFF =
        """$LEAVING|outbound|outward|hinflug|hinfahrt|hinreise|abholung|anmietung|übernahme|pick-?up|""" +
            """collect(?:ion)?|aller|andata|ritiro|prise en charge"""
    private const val DOOR_TIMES =
        """doors(?: open)?|gates(?: open)?|admission|einlass|ouverture des portes|apertura (?:delle )?porte"""

    /** The day a trip or a hire sets off on. */
    val departingLabel = foldedRegex("""^[ *•-]{0,3}((?:$SETTING_OFF))(?![\p{L}])""")

    /** A label opens a cell, and a time's label may also follow a comma. */
    val dateLabel = foldedRegex("""^[ *•-]{0,3}$ANEW($DATES)(?![\p{L}])""")
    val timeLabel = foldedRegex("""(?:^[ *•-]{0,3}|[,;|·(/] ?)$ANEW($STARTS|$TIMES|$DOOR_TIMES)(?![\p{L}])""")
    val dateHeading = foldedRegex("""$ANEW(?:$DATES):?""")
    val timeHeading = foldedRegex("""(?:$STARTS|$TIMES|$DOOR_TIMES):?""")
    val onlyTime = foldedRegex("""(?:time|uhrzeit|zeit|heure|orario|ore|ora):?""")
    val start = foldedRegex("""^(?:$STARTS)""")
    val leaving = foldedRegex(LEAVING)
    val tripEnd = foldedRegex("""(?:$TRIP_ENDS):?""")
    val doors = foldedRegex("""^(?:$DOOR_TIMES)""")

    /** An arrival's own time, which on a journey is not the start. A home visit's arrival window is. */
    val arrivalHour = foldedRegex("""arrival(?: time)?|ankunftszeit""")
    val arrivalTime = foldedRegex("""^(?:an|arr\.?|arrival|arrivee|arrivo) """)

    /** A leaving and an arriving label over their times, in one run of rows. */
    val leavesAt = foldedRegex("""(?<![\p{L}])(?:$LEAVING|ab) ?:""" + NEAR_A_TIME)
    val arrivesAt = foldedRegex("""(?<![\p{L}])(?:ankunft|arrival|arrives|arrivee|arrivo|an) ?:""" + NEAR_A_TIME)
    val bareTime = foldedRegex("""(?:(?:ab|dep\.?|$LEAVING):? )?\d{1,2}[:.h]\d\d(?: ?(?:uhr|am|pm))?""")
    val departing = foldedRegex("""(?:$SETTING_OFF):?""")
    val fromHeading = foldedRegex("""(?:von|from|ab|da|de):?""")
    val toHeading = foldedRegex("""(?:nach|to|an|a):?""")
    val leavingColumn = foldedRegex("""(?:dep\.?|ab|$LEAVING):?""")
    val arrivalColumn = foldedRegex("""(?:arr\.?|an|arrival|arrives|ankunft|arrivee|arrivo):?""")

    /** A line that names the time of something else than leaving. */
    val notLeaving =
        wholeWords(
            listOf("check-?in", "boarding", "arrival", "ankunft", "arrivee", "arrivo", "doors", "einlass") +
                listOf("enregistrement", "embarquement", "imbarco"),
        )
    val homeward =
        foldedRegex(
            """(?:return|drop-?off|retour|restitution|rückflug|rückfahrt|rückreise|rückgabe|ritorno|""" +
                """riconsegna|inbound):?""",
        )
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
                listOf(
                    "binario",
                    "volo",
                    "votre vol",
                    "platea",
                    "posti",
                    "departure",
                    "abfahrt",
                    "départ",
                    "partenza",
                ) +
                listOf("sailing", "ferry"),
        )

    val visit =
        wholeWords(
            listOf("appointment", "reservation", "booking", "booked", "visit", "table", "trip", "class", "lesson") +
                listOf("\\p{L}{0,14}termin", "\\p{L}{0,14}buchung", "reservierung", "besuch", "tisch", "reise") +
                listOf("kurs", "rendez-vous", "réservation", "visite", "voyage", "cours", "séjour") +
                listOf("terminbestätigung", "terminerinnerung", "spitaleintritt", "eintritt ins") +
                listOf("appuntamento", "prenotazione", "visita", "viaggio", "corso", "soggiorno", "tavolo") +
                listOf("inscription", "\\p{L}{0,14}anmeldung", "iscrizione", "enrolment", "enrollment") +
                listOf("angemeldet", "iscritt[oa]", "inscrite?"),
        )

    val anotherMatter =
        wholeWords(
            listOf("invoice", "\\p{L}{0,14}rechnung", "facture", "fattura", "delivery", "\\p{L}{0,14}lieferung") +
                listOf("parcel", "paket", "colis", "pacco", "livraison", "consegna", "shipment", "sendung") +
                listOf("freight", "cargo", "fracht\\p{L}{0,14}") +
                listOf("payment", "zahlung", "paiement", "pagamento", "sign-?in", "log-?in", "password") +
                listOf("passwort", "survey", "umfrage", "sondage", "sondaggio", "maintenance") +
                listOf("wartung\\p{L}{0,14}", "manutenzione", "book now", "register now", "jetzt anmelden") +
                listOf("jetzt buchen", "réservez vite", "prenota ora") +
                listOf("(?:book|buy|get) your tickets", "tickets (?:are )?on sale") +
                // A numbered ticket is a support case.
                listOf("ticket ?#?[0-9]{2,}", "support", "incident", "helpdesk"),
        )

    /** What a mail opens with about a support case or a sign-in. "Sign in to see your booking" is neither. */
    val alertOpening =
        wholeWords(listOf("ticket ?#[0-9]{2,}", "new (?:sign|log)-?in", "(?:sign|log)-?in (?:alert|attempt)"))

    val orderOrSum =
        wholeWords(
            // "Vous l'aviez commandé" is a verb and no order.
            listOf("order", "bestellung", "(?<!avez |aviez |a |ont )commande", "ordine", "total", "amount") +
                listOf("betrag", "summe", "montant") +
                listOf("importo", "totale", "account", "konto"),
        )
}
