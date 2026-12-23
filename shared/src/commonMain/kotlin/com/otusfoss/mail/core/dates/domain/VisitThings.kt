package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.wholeWords

/*
 * What a visit is: something one is booked for, or a verb that says the sender takes the reader in
 * or comes to them. A German compound counts by its last part, so a new "Schnuppertermin" or
 * "Beratungsgespräch" needs no entry. Compounds that end alike and are no visit are named.
 */

private val ENGLISH_THINGS =
    listOf("appointments?", "bookings?", "reservations?", "table(?! of)", "visit", "consultation", "check-?up") +
        listOf("flights?", "trip", "stay(?! tuned)", "interview", "viewing", "inspection", "class", "lessons?") +
        listOf("(?<!of )course", "session", "call", "fitting", "examination", "exam", "screening", "scan") +
        listOf("vaccination", "jab", "treatment", "massage", "haircut", "surgery", "procedure", "tour") +
        listOf("workshop", "seminar", "meeting", "rehearsal", "training", "induction", "assessment", "webinar") +
        listOf("check-?in", "tickets?", "e-tickets?", "installation", "drop-?off", "physio(?:therapy)?") +
        listOf("mot(?! de )") +
        listOf("(?:car|boiler|heating|gas|annual|vehicle|tyre) service", "service (?:visit|appointment|call)") +
        listOf("(?:eye|driving|blood|hearing) test")

/** The last part of a German compound, and the first parts that make it something else. */
private fun compound(
    last: String,
    notAfter: String = "",
    prefix: Int = 0,
): String {
    val other = if (notAfter.isEmpty()) "" else """(?!(?:$notAfter)\p{L}{0,8}$last)"""
    return """$other\p{L}{$prefix,24}$last(?:s|es|e|en|n)?"""
}

private val GERMAN_THINGS =
    listOf(
        compound(
            "termin",
            "zustell|liefer|abbuchung|zahl|abgabe|geburt|einsende|anmelde|melde|fälligkeit|redaktion|wahl|" +
                "kündigung|stich|rückgabe|entsorgung|abfuhr|versand|erscheinung|verkauf|aktion|bestell|einreich|" +
                "sende|start|veröffentlichung|buchung|rechnung|fertigstellung|sperr",
        ),
        compound("gespräch"),
        compound("lektion"),
        compound("stunde", "arbeit|öffnung|stern|viertel|über|mehr", prefix = 3),
        compound("kurs", "wechsel|aktien|börsen|devisen|tages|kon|ex|dis|ver"),
        compound("besuch"),
        compound("führung", "geschäfts|aus|durch|ein|auf|vor|amts|buch|mitarbeiter|unternehmens|betriebs"),
        compound("buchung", "ab|aus|um|zu|ver"),
        compound("reservierung"),
        compound("wartung", "system|server|netz|daten|web", prefix = 3),
        compound("flug"),
        compound("reise"),
        compound("montage", prefix = 3),
        compound("untersuchung"),
        compound("kontrolle", "zoll|ausweis|pass|fahrkarten|ticket|qualitäts|grenz|verkehrs|polizei"),
        compound("besichtigung"),
        compound("beratung"),
        compound("besprechung"),
        compound("behandlung"),
        compound("sitzung"),
        compound("impfung"),
        compound("messung"),
        compound("training"),
        compound("prüfung", "über|steuer|nach"),
    ) +
        listOf("vorsorge", "zahnreinigung", "anprobe", "elternabend", "kennenlernen", "tisch", "aufenthalt") +
        listOf("schulung", "eintrittskarten?")

private val FRENCH_THINGS =
    listOf("rendez-vous", "consultation", "visite", "vol", "sejour", "seance", "cours", "examen", "entretien") +
        listOf("controle", "atelier", "reunion", "formation", "billets?", "intervention", "soin", "lecon")

private val ITALIAN_THINGS =
    listOf("appuntamento", "prenotazione", "visita", "volo", "soggiorno", "seduta", "lezione", "corso") +
        listOf("colloquio", "incontro", "riunione", "esame", "controllo", "tavolo", "revisione", "intervento") +
        listOf("trattamento", "vaccinazione", "bigliett[oi]")

private const val VISITOR = "engineer|technician|installer|plumber|electrician|surveyor|fitter"

/** Verbs that take the reader in, or bring somebody to them. */
private val VERBS =
    listOf("you(?:'re| are)(?: all)? (?:booked(?: in)?|registered|expected|signed up|scheduled|down)") +
        listOf("(?:booked|scheduled|signed) you(?: in)?", "welcom(?:e|ing) you", "(?:see|seeing) you") +
        listOf("expect(?:ing)? (?:you|your (?:car|vehicle))", "will be with you", "interviewing you") +
        listOf("(?:$VISITOR) will (?:visit|call|come|arrive|be with you)", "wir sehen uns") +
        listOf("(?:look|looking) forward to seeing") +
        listOf("wir erwarten (?:sie|dich|euch|ihr (?:fahrzeug|auto)|dein (?:fahrzeug|auto)|euer (?:fahrzeug|auto))") +
        listOf(
            "begrußen",
            "begrüssen",
            "empfangen zu dürfen",
            "techniker(?:in)? (?:besucht|kommt)",
            "kommt (?:der|die|unser\\p{L}{0,2}) \\p{L}{0,16}(?:techniker|monteur)\\p{L}{0,2}",
        ) +
        listOf("vous accueillir", "nous (?:vous|t') ?attendons", "on vous attend", "vous attendrons") +
        listOf("nous attendons votre (?:vehicule|voiture)", "technicien(?:ne)? (?:passera|viendra)") +
        listOf("(?:la|vi|ti|l') ?aspettiamo", "accoglier(?:la|ti|vi)", "tecnico (?:passera|verra)") +
        // The reader has been put down for it.
        listOf("(?:sie|dich|euch) (?:\\p{L}{1,10} )?(?:eingetragen|vorgemerkt|eingeplant)") +
        listOf("nous vous avons (?:inscrite?|réinscrite?|notée?)", "(?:la|l'|ti) ?abbiamo (?:segnat|inserit)[oa]") +
        listOf("aspettiamo la (?:sua|tua) (?:auto|vettura|macchina)") +
        listOf("(?:i|we)(?:'ve| have) got you (?:down|booked in)") +
        listOf(
            "(?:ich habe|habe ich) (?:sie|dich|euch|ihnen|dir)" +
                "$SAME_SENTENCE{0,60}?(?:eingetragen|vorgemerkt|eingeplant)",
            "(?:sie sind|du bist|ihr seid) $SAME_SENTENCE{0,60}?(?:angemeldet|eingetragen|vorgemerkt|eingeplant)",
        )

/** [ENGLISH_THINGS] as a pattern over text as written, for "Tom's exam". */
internal val ENGLISH_THING_PATTERN: String = ENGLISH_THINGS.joinToString("|")

/** "Bella is booked in": somebody is down for a day, whom the sender's reader answers for. */
private val DOWN_FOR =
    listOf("(?:is|are) booked in", "(?:ist|sind) (?:bei uns )?(?:eingetragen|angemeldet|vorgemerkt)") +
        listOf("(?:est|sont) (?:inscrite?s?|attendue?s?)", "(?:e|sono) (?:prenotat[oaie]|segnat[oaie])")

internal val VISIT_THING = wholeWords(ENGLISH_THINGS + GERMAN_THINGS + FRENCH_THINGS + ITALIAN_THINGS + VERBS)

internal val SOMEBODY_DOWN = wholeWords(DOWN_FOR)

/** The nouns of [VISIT_THING] alone. */
internal val VISIT_NOUN = wholeWords(ENGLISH_THINGS + GERMAN_THINGS + FRENCH_THINGS + ITALIAN_THINGS)

/** [VISIT_NOUN] as a pattern, for a rule that asks what stands before one. */
internal val THING_PATTERN: String = VISIT_NOUN.pattern
