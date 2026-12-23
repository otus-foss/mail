package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/** What a whole mail speaks of, which decides what its labels and verbs can mean. Each is read once. */
internal class MailWords(
    private val lines: List<DateLine> = emptyList(),
) {
    private val whole by lazy { lines.joinToString(" ") { it.folded } }
    private val distinct by lazy { lines.distinct() }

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

    /** Things counted out, "1 x wooden train set", which leave and arrive as parcels do. */
    val goods by lazy { distinct.any { QUANTITY.containsMatchIn(it.folded) } && !TRAVELLERS.containsMatchIn(whole) }

    /** Whether the mail asks anyone to sign up, and does not say that the reader has. */
    val advert by lazy { SIGN_UP.containsMatchIn(whole) && !SIGNED_UP.containsMatchIn(whole) }

    /** A bill, a fee or a request to the reader. Without one a "Due" column is somebody's plan. */
    val asksSomething by lazy {
        lends || OWED_OR_ASKED.containsMatchIn(whole) || MONEY.containsMatchIn(whole) ||
            REQUESTS.containsMatchIn(whole) ||
            distinct.any { it.dates.isEmpty() && IMPERATIVE.matchesAt(it.folded, 0) }
    }

    /** Whether the mail tells the reader how to attend: what to bring, or how to say they cannot. */
    val attends by lazy { ATTENDING.containsMatchIn(whole) }

    /** Whether the mail says the reader has booked or applied, which makes "the lesson" theirs. */
    val taken by lazy { TAKEN_UP.containsMatchIn(whole) }

    /** Whether a line confirms a booking. */
    val confirmed by lazy { distinct.any { saysConfirmed(it.folded) } }

    /** A library prints "Due date:" once for each book. */
    val lends by lazy { LENDS.containsMatchIn(whole) }

    val pregnancy by lazy { PREGNANCY.containsMatchIn(whole) }

    /** An account or an app, one of which a trial is of. */
    val account by lazy { ACCOUNT.containsMatchIn(whole) }
}

private const val OPENING_LINES = 3

/** A ticket in French and Italian, which a gift voucher and a greeting card are not. */
private const val BILLET = "billets?(?! cadeaux?)"
private const val BIGLIETTO = "bigliett[oi](?! (?:regalo|d'auguri|di auguri))"

private val QUANTITY = Regex("""^[-*•· ]{0,3}\d{1,3} ?[x×] \p{L}""")

/** What a "2 x" line counts where it is no goods: people, seats and nights. */
private val TRAVELLERS =
    wholeWords(
        listOf(
            "adults?",
            "passengers?",
            "\\p{L}{0,12}tickets?",
            "seats? \\d{1,4}",
            "boarding",
            "flights?",
            "platform",
        ) +
            listOf("standing", "rooms?", "nights?", "zimmer", "chambre", "camera", "rental", "car hire", "mietwagen") +
            listOf("noleggio", "check-?in", "reisende", "erwachsene", "adultes?", "adulti", BILLET, BIGLIETTO),
    )

private val ATTENDING =
    wholeWords(
        listOf("please (?:bring|arrive)", "if you (?:can't|cannot|are unable to) (?:make|attend)") +
            listOf("bitte bringen", "falls (?:sie|du) verhindert", "veuillez (?:apporter|arriver)") +
            listOf("en cas d'empêchement", "si prega di (?:portare|arrivare)", "se non (?:puo|può|puoi) venire"),
    )

private val TAKEN_UP =
    wholeWords(
        listOf("(?:thanks|thank you) for (?:booking|your (?:booking|application|reservation|registration))") +
            listOf("you(?:'ve| have) booked", "(?:ihre|deine) (?:buchung|anmeldung|bewerbung)") +
            listOf("votre (?:réservation|candidature|inscription)") +
            listOf("(?:la sua|la tua) (?:prenotazione|candidatura|iscrizione)"),
    )

private val SIGN_UP =
    wholeWords(
        listOf("register (?:now|today|here)", "sign up", "save your (?:seat|spot|place)") +
            listOf("join us(?! for (?:our|my) (?:wedding|party|birthday|christening|anniversary))") +
            listOf("reserve your (?:seat|spot|place)", "book your (?:seat|spot|place)", "jetzt anmelden") +
            listOf("inscrivez-vous", "iscriviti", "melden sie sich (?:jetzt )?an") +
            listOf("book (?:your|an?) (?:appointment|slot|visit)", "book (?:now|online)"),
    )

private val SIGNED_UP =
    wholeWords(
        listOf(
            "you(?:'re| are) (?:registered|booked|signed up)",
            "(?<!book )your (?:registration|booking|appointment|ticket)",
        ) +
            listOf("sie sind angemeldet", "ihre (?:anmeldung|buchung)", "votre (?:inscription|réservation)") +
            listOf("la (?:tua|sua) (?:iscrizione|prenotazione)"),
    )

private val OWED_OR_ASKED =
    wholeWords(
        listOf("invoices?", "bills?", "\\p{L}{0,20}rechnung\\p{L}{0,16}", "factures?", "fattur[ae]", "bollett[ae]") +
            listOf("fees?", "\\p{L}{0,16}gebühr(?:en)?", "frais", "tass[ae]", "tax(?:es)?", "\\p{L}{0,12}steuern?") +
            listOf("rent", "\\p{L}{0,8}miete", "loyer", "affitto", "premiums?", "\\p{L}{0,12}prämie") +
            listOf("cotisations?", "\\p{L}{0,16}beitr(?:ag|äge)", "contribut[oi]", "instal?ments?", "rata", "loans?") +
            listOf("amounts?", "\\p{L}{0,12}betrag", "montant", "import[oi]", "balance", "solde", "saldo") +
            listOf("pay", "payments?", "payable", "payer", "paiements?", "pagare", "pagamento") +
            listOf("\\p{L}{0,16}zahlung\\p{L}{0,8}", "zahlbar", "mahnung") +
            listOf("reply", "respond", "rsvp", "return by", "submission", "registration", "inscription") +
            listOf("anmeldeschluss", "einsendeschluss", "abgabe\\p{L}{0,8}"),
    )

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
        listOf("tickets?", "e-tickets?", "e-billets?", BILLET, BIGLIETTO, "fahrkarten?", "eintrittskarten?") +
            listOf("seats?", "sitzpl(?:atz|ätze)", "parkett", "abendkasse", "trains?", "tgv", "treno", "flights?") +
            listOf("\\p{L}{0,8}flug", "vols?", "volo", "reihe \\d{1,3}", "row [a-z0-9]{1,3}", "fila \\d{1,3}"),
    )
private val SEATS =
    wholeWords(
        listOf("seats? \\d{1,4}", "row [a-z0-9]{1,3},? seats?", "reihe \\d{1,3}", "pl(?:atz|ätze) \\d{1,4}") +
            listOf("rang \\d{1,3}", "places? (?:n° ?)?\\d{1,4}", "fila \\d{1,3}", "post[oi] \\d{1,4}"),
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
        listOf("loans?", "borrowed", "librar(?:y|ies)", "ausgeliehen", "ausleihen?", "\\p{L}{0,12}bibliothek") +
            listOf("emprunts?", "empruntée?s?", "médiathèque", "prestit[oi]", "biblioteca"),
    )
private val PREGNANCY =
    wholeWords(
        listOf("baby", "pregnan(?:t|cy)", "midwife", "geburtstermin", "schwanger\\p{L}{0,8}", "hebamme") +
            listOf("grossesse", "sage-femme", "gravidanza", "ostetrica"),
    )
private val ACCOUNT =
    wholeWords(listOf("account", "app", "konto", "compte", "application", "abbonamento"))
