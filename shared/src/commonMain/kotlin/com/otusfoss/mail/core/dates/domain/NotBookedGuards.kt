package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether the mail asks for a booking, offers one or waits for a yes, so that a day in its words is
 * no event. It takes the subject or heading, or a sentence about this booking: one stray word such as
 * "our offers" in a footer says nothing. A mail that says it is confirmed keeps its day, whatever
 * else it offers. [title] is the folded subject and [lines] are all lines of the mail.
 */
internal fun saysNotBooked(
    title: String,
    lines: List<DateLine>,
): Boolean {
    val opening =
        lines
            .firstOrNull()
            ?.folded
            ?.takeIf { it.length <= HEADING_LENGTH }
            .orEmpty()
    val headings = listOf(title, opening)
    val sentences = lines.flatMap { it.sentences() }
    val pending =
        headings.any(::headsSomethingOpen) ||
            sentences.any { saysStillOpen(it) && !isHypothetical(it) }
    return pending && (headings + sentences).none(::saysConfirmed)
}

/** "Your quote" heads an offer, and "Your quote visit" an appointment. */
private fun headsSomethingOpen(heading: String): Boolean =
    REQUEST_HEADING.containsMatchIn(heading) ||
        (OFFER_HEADING.containsMatchIn(heading) && !APPOINTMENT_HEADING.containsMatchIn(heading))

/** An e-mail address awaits confirmation too, so those words need a booking's word beside them. */
private fun saysStillOpen(sentence: String): Boolean =
    PENDING.containsMatchIn(sentence) || (UNCONFIRMED_YET.containsMatchIn(sentence) && namesABooking(sentence))

/** "We will confirm it" and "your request was received" confirm no booking. */
private fun saysConfirmed(sentence: String): Boolean =
    CONFIRMED.containsMatchIn(sentence) &&
        !NOT_YET.containsMatchIn(sentence) &&
        !sentence.endsWith('?') &&
        !isHypothetical(sentence)

private const val HEADING_LENGTH = 60

private val REQUEST_HEADING =
    wholeWords(
        listOf("(?:booking|reservation|appointment|table) (?:request|enquiry|inquiry)", "request received") +
            listOf("(?:price|fare) alert", "prices from", "(?:complete|finish) your (?:booking|reservation)") +
            listOf("still (?:thinking|available)", "awaiting confirmation", "(?:your )?(?:basket|cart)") +
            listOf("\\p{L}{0,20}anfrage", "terminvorschlag", "preisalarm", "\\p{L}{0,20}warenkorb") +
            listOf("demande de", "demande d'", "votre demande", "votre panier", "alerte prix") +
            listOf("richiesta", "carrello"),
    )

private val OFFER_HEADING =
    wholeWords(
        listOf("(?:your|our) (?:booking )?(?:request|enquiry|inquiry|quote|estimate|offer|proposal)") +
            listOf("quotation", "quote (?:for|no|nr)", "proposal", "\\p{L}{0,20}(?:angebot|offerte)") +
            listOf("kostenvoranschlag", "devis", "proposition", "preventivo", "proposta"),
    )

private val APPOINTMENT_HEADING =
    wholeWords(
        listOf("appointment", "meeting", "visit", "\\p{L}{0,20}(?:termin|sitzung|besprechung|besichtigung)") +
            listOf("rendez-vous", "réunion", "visite", "appuntamento", "riunione", "sopralluogo"),
    )

private val PENDING =
    Regex(
        wholeWords(
            listOf("received your (?:booking |reservation )?(?:request|enquiry|inquiry)") +
                listOf("thank you for your (?:booking |reservation )?(?:request|enquiry|inquiry)") +
                listOf("your (?:booking |reservation )?request (?:has been |was )?received") +
                listOf("we(?:'ll| will) (?:get back to you|be in touch)", "let you know (?:whether|within)") +
                listOf("(?:complete|finish) your (?:booking|reservation|purchase)") +
                listOf("in your (?:basket|cart)", "you left (?:something )?behind") +
                listOf("here(?:'s| is) (?:our|your) (?:offer|quote|proposal)") +
                listOf("we can offer you (?:the following|a|an)", "we (?:would|'d) like to (?:propose|suggest|offer)") +
                listOf("(?:saved search|watch(?:ing)? this (?:search|trip|flight))") +
                listOf("prices? (?:have |has )?(?:dropped|fallen|changed)") +
                listOf("ihre (?:\\p{L}{0,20})?anfrage (?:erhalten|ist (?:bei uns )?eingegangen)") +
                listOf("deine (?:\\p{L}{0,20})?anfrage (?:erhalten|ist (?:bei uns )?eingegangen)") +
                listOf("(?:vielen dank|danke) für (?:ihre|deine) (?:\\p{L}{0,20})?anfrage") +
                listOf("wir melden uns(?! nicht)", "melden (?:wir )?uns (?:mit|bei)", "wir schlagen") +
                listOf("prüfen (?:wir )?die verfügbarkeit", "unterbreiten wir", "(?:folgendes|unser) angebot") +
                listOf("sobald sie zusagen") +
                listOf("im (?:\\p{L}{0,10})?warenkorb", "in (?:deinem|ihrem) warenkorb") +
                listOf("(?:buchung|reservierung) (?:jetzt )?(?:abschliessen|abschließen)") +
                listOf("bien reçu votre demande", "merci (?:pour|de) votre demande") +
                listOf("nous (?:reviendrons|revenons) vers vous") +
                listOf("voici (?:notre|votre) (?:devis|proposition|offre)") +
                listOf("nous vous proposons (?:le |la )?(?:lundi|mardi|mercredi|jeudi|vendredi|samedi|\\d)") +
                listOf("nous vous proposons (?:les|ces) (?:dates|créneaux|horaires)") +
                listOf("(?:finalisez|terminez|complétez) votre réservation", "dans votre panier") +
                listOf("abbiamo ricevuto la (?:tua|sua|vostra) richiesta") +
                listOf("grazie per (?:la )?(?:tua |sua )?richiesta") +
                listOf("(?:le|ti|vi) (?:faremo sapere|risponderemo|ricontatteremo)") +
                listOf("ecco (?:il|la) (?:\\p{L}{0,10} )?(?:preventivo|proposta)") +
                listOf("(?:le|ti) proponiamo (?:il|la|un|una|\\d)", "nel carrello") +
                listOf("completa (?:la )?(?:tua )?prenotazione"),
        ).pattern +
            // A proposed time is asked about. "Passt Ihnen der Termin nicht, …" is small print.
            """|(?<![\p{L}])(?:would .{0,60}(?:work|suit)|passt ihnen|passt es ihnen|passt dir|vous conviendrait|""" +
            """vous convient|le va bene|ti va bene)(?![\p{L}])[^.!?]{0,60}\?""",
    )

private val UNCONFIRMED_YET =
    wholeWords(
        listOf("(?:awaiting|pending) confirmation", "not (?:yet )?(?:been )?(?:confirmed|booked)") +
            listOf("noch nicht (?:bestätigt|gebucht)", "wartet auf bestätigung", "en attente de confirmation") +
            listOf("pas encore confirmée?", "in attesa di conferma", "non (?:è )?ancora confermat[oa]"),
    )

private val CONFIRMED =
    wholeWords(
        listOf("confirmed", "(?:booking|reservation) confirmation", "you(?:'re| are) (?:all )?booked") +
            listOf("is booked", "we have (?:booked|reserved)", "confirmation of your (?:booking|reservation)") +
            listOf("bestätigt", "(?:buchungs|reservierungs|termin)bestätigung", "wir bestätigen") +
            listOf("ist (?:für sie )?(?:gebucht|reserviert)", "confirmée?s?", "nous confirmons", "est réservée?") +
            listOf("confirmation de (?:votre )?(?:réservation|rendez-vous)", "confermat[oaie]", "confermiamo") +
            listOf("conferma (?:di |della |di avvenuta )?prenotazione", "è prenotat[oa]"),
    )

private val NOT_YET =
    wholeWords(
        listOf("not", "yet", "will", "would", "once", "until", "as soon as", "to be", "received", "receipt") +
            listOf("nicht", "noch", "wird", "werden", "sobald", "erst wenn", "erhalt", "eingang") +
            listOf("pas", "sera", "seront", "des que", "une fois", "reçu", "réception") +
            listOf("non", "ancora", "sarà", "saranno", "appena", "quando", "ricevuto", "ricezione"),
    )
