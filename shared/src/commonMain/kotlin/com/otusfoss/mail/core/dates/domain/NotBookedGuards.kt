package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether the mail asks for a booking, offers one or waits for a yes, so that a day in its words is
 * no event. It takes the subject or heading, or a sentence about this booking: one stray word such as
 * "our offers" in a footer says nothing. A mail that says it is confirmed keeps its day, whatever
 * else it offers. A shop that waits for whoever comes books nobody either. [title] is the folded
 * subject and [lines] are all lines of the mail.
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
    val sentences = lines.distinctSentences()
    val appointed = sentences.any(::statesTheAppointment)
    val pending =
        headings.any(::headsSomethingOpen) ||
            sentences.any { saysStillOpen(it, title, appointed) && !it.isSupposed() }
    return waitsForWhoeverComes(sentences, title) ||
        (pending && (headings + sentences).none(::saysConfirmed) && sentences.none(::isInvitedAtATime))
}

/** "Your quote" heads an offer, and "Your quote visit" an appointment. A "pre-book" heads an advert. */
private fun headsSomethingOpen(heading: String): Boolean =
    REQUEST_HEADING.containsMatchIn(heading) ||
        (OFFER_HEADING.containsMatchIn(heading) && !APPOINTMENT_HEADING.containsMatchIn(heading))

/**
 * An e-mail address awaits confirmation too, and any payment can fail, so those words need a
 * booking's word beside them or in the subject [title].
 */
private fun saysStillOpen(
    sentence: String,
    title: String,
    appointed: Boolean,
): Boolean =
    PENDING.containsMatchIn(sentence.withoutOtherNews(appointed)) ||
        (UNCONFIRMED_YET.containsMatchIn(sentence) && namesABooking(sentence)) ||
        (PAYMENT_FAILED.containsMatchIn(sentence) && (namesABooking(sentence) || namesABooking(title)))

/** "Your appointment is on Monday" says that there is one. */
private fun statesTheAppointment(sentence: String): Boolean =
    APPOINTED.containsMatchIn(sentence) && !sentence.endsWith('?') && !sentence.isSupposed()

/**
 * A promise to be in touch about the results holds nothing open, and beside an [appointed] day
 * neither does a thank-you for the request.
 */
private fun String.withoutOtherNews(appointed: Boolean): String {
    val said = NEWS_OF_OTHERS.replace(this, " ")
    return if (appointed) THANKS_FOR_ASKING.replace(said, " ") else said
}

private val APPOINTED =
    wholeWords(
        WELCOMES +
            listOf("your (?:appointment|booking|reservation) is (?:on|at|booked for)", "made you an appointment") +
            listOf(
                "ihr termin (?:ist|findet) am",
                "einen termin (?:[^.!?]|(?<=\\d)\\.){0,60}? (?:eingetragen|vorgemerkt|reserviert)",
            ) +
            listOf("votre rendez-vous est (?:(?:fixé|prévu) )?(?:le|au)", "il (?:suo|tuo) appuntamento è"),
    )

private val THANKS_FOR_ASKING =
    wholeWords(
        listOf("thank you for your (?:booking |reservation )?(?:request|enquiry|inquiry)") +
            listOf("(?:vielen dank|danke) für (?:ihre|deine) \\p{L}{0,20}anfrage", "merci (?:pour|de) votre demande") +
            listOf("grazie per (?:la )?(?:tua |sua )?richiesta"),
    )

/** A promise of news that says it is about something other than the booking. */
private val NEWS_OF_OTHERS =
    foldedRegex(
        """(?<![\p{L}])(?:be in touch|get back to you|melden uns|reviendrons vers vous|revenons vers vous)""" +
            """(?=(?: \p{L}{1,12}){0,2}? (?:about|with|regarding|mit|wegen|avec|concernant) """ +
            """(?![^.!?]{0,40}?(?:confirm|book|reserv|appointment|request|enquir|inquir|availab|date|time|slot|""" +
            """offer|quote|proposal|termin|buchung|anfrage|bestätig|angebot|offerte|vorschlag|verfügbar|""" +
            """rendez-vous|demande|devis|proposition|disponib|créneau)))""",
    )

/** "We will confirm it" and "your request was received" confirm no booking. */
internal fun saysConfirmed(sentence: String): Boolean =
    CONFIRMED.containsMatchIn(sentence) &&
        !NOT_YET.containsMatchIn(sentence) &&
        !sentence.endsWith('?') &&
        !sentence.isSupposed()

private const val HEADING_LENGTH = 60

private val REQUEST_HEADING =
    wholeWords(
        listOf("(?:booking|reservation|appointment|table) (?:request|enquiry|inquiry)", "request received") +
            listOf("(?:price|fare) alert", "prices from", "(?:complete|finish) your (?:booking|reservation)") +
            listOf("still (?:thinking|available)", "awaiting confirmation", "(?:your )?(?:basket|cart)") +
            listOf("\\p{L}{0,20}anfrage", "terminvorschlag", "preisalarm", "\\p{L}{0,20}warenkorb") +
            listOf("demande de", "demande d'", "votre demande", "votre panier", "alerte prix") +
            listOf("pre-?book", "on hold", "not (?:yet )?(?:complete|finished)", "(?:noch )?nicht abgeschlossen") +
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
                listOf("you (?:started|began) (?:a )?(?:booking|reservation)") +
                listOf(
                    "(?:haven't|have not|didn't|did not) (?:yet )?(?:completed?|finish(?:ed)?) (?:your|the) " +
                        "(?:booking|reservation)",
                ) +
                listOf(
                    "vous avez commencé une réservation",
                    "vous n'avez pas (?:encore )?(?:terminé|finalisé) " +
                        "(?:votre|la) réservation",
                ) +
                listOf(
                    "non (?:hai|ha|avete) (?:ancora )?(?:completato|concluso|finito) la (?:tua |sua )?prenotazione",
                ) +
                listOf("in your (?:basket|cart)", "you left (?:something )?behind") +
                listOf("here(?:'s| is) (?:our|your) (?:offer|quote|proposal)") +
                listOf("we can offer you (?:the following|a|an)", "we (?:would|'d) like to (?:propose|suggest|offer)") +
                listOf("(?:saved search|watch(?:ing)? this (?:search|trip|flight))") +
                listOf("prices? (?:have |has )?(?:dropped|fallen|changed)") +
                listOf("ihre (?:\\p{L}{0,20})?anfrage (?:erhalten|ist (?:bei uns )?eingegangen)") +
                listOf("deine (?:\\p{L}{0,20})?anfrage (?:erhalten|ist (?:bei uns )?eingegangen)") +
                listOf("(?:vielen dank|danke) für (?:ihre|deine) (?:\\p{L}{0,20})?anfrage") +
                listOf(
                    "wir melden uns(?! nicht| in der regel| normalerweise| üblicherweise)",
                    "melden (?:wir )?uns (?:mit|bei)",
                    "wir schlagen",
                ) +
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
                listOf("completa (?:la )?(?:tua )?prenotazione") +
                // Held, waiting, saved or only looked at.
                listOf("(?:booking|reservation) is (?:currently |still )?on hold", "pay (?:now )?to confirm") +
                listOf(
                    "(?:you(?:'re| are| have been)|you've been)(?: now)? " +
                        "(?:on|added to) (?:the|our|a) wait(?:ing )?list",
                ) +
                listOf("(?:sie stehen|du stehst|sie sind|du bist)(?: nun| jetzt)? auf der warteliste") +
                listOf("vous êtes(?: inscrite?)? sur (?:la )?liste d'attente", "(?:sei|è) in lista d'attesa") +
                listOf(
                    "you(?:'ve| have)? saved (?:this|these) (?:\\p{L}{1,12} )?" +
                        "(?:stays?|trips?|rooms?|search|flights?|events?)",
                ) +
                listOf("you (?:looked|were looking) at", "you (?:recently )?viewed (?:this|these)") +
                listOf("to secure (?:your|the|this) (?:room|place|spot|booking|table|seat|stay|dates)") +
                listOf("(?:invites?|inviting) you to pre-?book") +
                listOf("um (?:ihr|dein|das) (?:zimmer|platz|buchung|tisch) zu sichern") +
                listOf("pour garantir votre (?:chambre|place|réservation|table)") +
                listOf("per garantire (?:la |il )?(?:tua |sua |tuo |suo )?(?:camera|prenotazione|posto|tavolo)") +
                listOf("provisionally (?:\\p{L}{1,12} )?(?:held|booked|reserved)", "provisoirement réservée?") +
                listOf("provisorisch(?: [^ .]{1,20}){0,6}? (?:reserviert|gebucht|vorgemerkt)") +
                listOf("prenotazione provvisoria", "prenotat[oa] provvisoriamente"),
        ).pattern +
            // A proposed time is asked about. "Passt Ihnen der Termin nicht, …" is small print.
            """|(?<![\p{L}])(?:would .{0,60}(?:work|suit)|passt ihnen|passt es ihnen|passt dir|vous conviendrait|""" +
            """vous convient|(?<!non )le va bene|(?<!non )ti va bene)(?![\p{L}])""" +
            // "Does the day not suit you? Ring us." is small print.
            """(?![^.!?]{0,60}?(?<![\p{L}])(?:nicht|pas)(?![\p{L}]))[^.!?]{0,60}\?""",
    )

private val PAYMENT_FAILED =
    wholeWords(
        listOf("payment (?:has )?failed", "payment (?:was )?(?:declined|unsuccessful)", "payment did not go through") +
            listOf("zahlung(?: ist)? fehlgeschlagen", "zahlung wurde abgelehnt", "paiement (?:a )?échoué") +
            listOf("paiement refusé", "pagamento (?:non riuscito|rifiutato|fallito)"),
    )

private val UNCONFIRMED_YET =
    wholeWords(
        listOf("(?:awaiting|pending) confirmation", "not (?:yet )?(?:been )?(?:confirmed|booked)") +
            listOf("noch nicht (?:bestätigt|gebucht)", "wartet auf bestätigung", "en attente de confirmation") +
            listOf("pas encore confirmée?", "in attesa di conferma", "non (?:è )?ancora confermat[oa]") +
            listOf(
                "not (?:yet )?(?:complete|completed|finished)",
                "noch nicht abgeschlossen",
                "pas (?:encore )?finalisée?",
            ) +
            listOf("non (?:è )?(?:ancora )?completat[oa]", "on hold", "en attente", "in sospeso"),
    )

private val CONFIRMED =
    wholeWords(
        listOf("confirmed", "(?:booking|reservation) confirmation", "you(?:'re| are) (?:all )?booked") +
            listOf("is booked", "we have (?:booked|reserved)", "confirmation of your (?:booking|reservation)") +
            listOf("bestätigt", "(?:buchungs|reservierungs|termin)bestätigung", "wir bestätigen") +
            listOf(
                "ist (?:(?:nun|jetzt|fest|verbindlich|für sie) ){0,2}(?:gebucht|reserviert)",
                "confirmée?s?",
                "nous confirmons",
                "est réservée?",
            ) +
            listOf("confirmation de (?:votre )?(?:réservation|rendez-vous)", "confermat[oaie]", "confermiamo") +
            listOf("conferma (?:di |della |di avvenuta )?prenotazione", "è prenotat[oa]"),
    )

private val NOT_YET =
    wholeWords(
        listOf("not", "yet", "will", "would", "once", "until", "as soon as", "to be", "received", "receipt") +
            listOf("nicht", "noch", "wird", "werden", "sobald", "erst wenn", "erhalt", "eingang") +
            listOf("pas", "sera", "seront", "des que", "une fois", "reçu", "réception") +
            listOf("non", "ancora", "sarà", "saranno", "appena", "quando", "ricevuto", "ricezione") +
            listOf("provisionally", "provisorisch", "vorläufig", "provisoirement", "provvisoria(?:mente)?"),
    )
