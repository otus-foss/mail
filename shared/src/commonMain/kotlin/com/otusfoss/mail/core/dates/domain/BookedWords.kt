package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/** Words for all a mail books, in one or in the plural. */
internal val WHOLE_BOOKING =
    foldedRegex(
        """(?<![\p{L}])(?:booking|reservation|trip|journey|itinerary|order|flights|trains|tickets|""" +
            """bookings|reservations|appointments|shows|events|termine|appuntamenti|prenotazioni|""" +
            """\p{L}{0,20}(?:buchung|reservierung|reise|flüge|züge|bestellung)|voyage|commande|vols|billets|""" +
            """prenotazione|viaggio|ordine|voli|biglietti)(?![\p{L}])""",
    )

/** Words for one thing of what a mail may book. */
internal val ONE_BOOKED =
    foldedRegex(
        """(?<![\p{L}])(?:flight|train|bus|ferry|crossing|ticket|concert|show|event|performance|screening|table|""" +
            """dinner|lunch|""" +
            """stay|room|rental|ride|appointment|visit|visite|visita|class|course|lesson|session|""" +
            """(?:rück|hin|anschluss|probe|stadtrund)?(?:flug|zug|fahrt)|tisch|aufenthalt|miet(?:wagen|auto)|""" +
            """\p{L}{0,20}(?:konzert|veranstaltung|vorstellung|zimmer|termins?|ticket|kurs)|vol|billet|spectacle|""" +
            """représentation|""" +
            """sejour|chambre|trajet|traversee|rendez-vous|cours|seance|volo|treno|biglietto|concerto|""" +
            """spettacolo|evento|événement|soggiorno|camera|tavolo|appuntamento|corso|lezione|""" +
            """rappresentazione)(?![\p{L}])""",
    )

/** Words that make a moved office or a fee that "entfällt" about a visit after all. */
internal val VISIT_WORDS =
    wholeWords(
        listOf("termin", "\\p{L}{0,20}termin", "kurs", "veranstaltung", "reservierung", "buchung", "sitzung") +
            listOf("behandlung", "rendez-vous", "réservation", "séance", "appuntamento", "prenotazione") +
            listOf("appointment", "visit", "reservation", "booking"),
    )
