package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * What a mail calls off beside the visit it states: an extra that was booked with it, another service on
 * the same day, or another practitioner's diary. Only the mail's own dates ask here. A later mail cannot
 * tell whether the cot or the doctor is all that the older one booked, so there the older date goes.
 */

/**
 * Those of the [calling] sentences that leave the visit of a mail with these [sentences] alone: what
 * they call off, the mail names nowhere else.
 */
internal fun callOffTheVisit(
    calling: List<Said>,
    title: String,
    sentences: List<Said>,
): List<Said> =
    calling.filterNot { said ->
        val beside = extraIn(said.words) ?: otherDiaryIn(said.words) ?: return@filterNot false
        beside !in title && sentences.none { it.words != said.words && beside in it.words }
    }

/** The extra that [sentence] calls off, when it names no booking or visit of the reader's beside it. */
private fun extraIn(sentence: String): String? =
    EXTRA.find(sentence)?.value?.takeUnless { BOOKED.containsMatchIn(sentence) }

/** The name of the practitioner whose appointments [sentence] calls off, when none of them is the reader's. */
private fun otherDiaryIn(sentence: String): String? =
    PRACTITIONER
        .find(sentence)
        ?.groupValues
        ?.get(1)
        ?.takeIf { THEIR_DIARY.containsMatchIn(sentence) && !THE_READER.containsMatchIn(sentence) }

private val EXTRA =
    foldedRegex(
        """(?<![\p{L}])(?:cot|extra bed|sunshade|parasol|parking space|car park space|breakfast|""" +
            """blood (?:test|draw)|kinderbett|zustellbett|sonnenschirm|parkplatz|stellplatz|frühstück|blutentnahme|""" +
            """lit (?:bébé|parapluie|d'appoint)|place de parking|petit-déjeuner|prise de sang|""" +
            """culla|letto aggiunto|ombrellone|posto auto|colazione|prelievo)(?![\p{L}])""",
    )

private val BOOKED =
    foldedRegex(
        """(?<![\p{L}])(?:booking|reservation|appointment|visit|stay|room|table|\p{L}{0,20}buchung|""" +
            """\p{L}{0,20}reservierung|\p{L}{0,20}termine?|zimmer|tisch|aufenthalt|réservation|rendez-vous|visite|""" +
            """séjour|chambre|prenotazione|appuntamento|visita|soggiorno|camera|tavolo|""" +
            // "Breakfast on your flight" is off with the flight left.
            """(?<!(?:on|auf|sur|dans|sul|nel)(?: \p{L}{1,10})? )(?:flight|\p{L}{0,8}flug|vol|volo))(?![\p{L}])""",
    )

private val PRACTITIONER =
    foldedRegex(
        """(?<![\p{L}])(?:dr|doctor|docteur|dottore|dottoressa|herr|frau|mr|mrs|ms|mme|sig\.ra)\.? """ +
            """(?:dr\.? )?(\p{L}[\p{L}'-]{1,20})""",
    )

/** "His patients", "seine Termine", "ses rendez-vous": a whole diary, and somebody else's. */
private val THEIR_DIARY =
    foldedRegex(
        """(?<![\p{L}])(?:his|her|their|seine[nr]?|ses|leurs|le sue|i suoi) (?:[\p{L}'-]{1,14} )?""" +
            """(?:appointments|patients|clinics|termine|patienten|sprechstunden|rendez-vous|consultations|""" +
            """patientes|appuntamenti|visite|pazienti)(?![\p{L}])""",
    )

private val THE_READER =
    foldedRegex(
        """(?<![\p{L}-])(?:you|your|yours|ihnen|dich|dir|euch|vous|votre|vos|vôtres?|toi|""" +
            """tuo|tua|vostr[oa])(?![\p{L}])""",
    )
