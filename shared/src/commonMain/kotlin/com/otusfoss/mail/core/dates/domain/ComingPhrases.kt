package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.overlappingWords
import com.otusfoss.mail.core.text.wholeWords

/*
 * Visits that no noun names: the sender expects the reader, invites them to talk, or sends somebody
 * to their home.
 */

/** "We look forward to seeing you on" and its likes. */
private val EXPECTING =
    listOf("see you", "seeing you", "wir sehen uns", "wir erwarten (?:sie|dich|euch)", "nous vous attendons") +
        listOf("on vous attend", "nous t'attendons", "(?:la|vi|ti) aspettiamo", "l'aspettiamo") +
        listOf(
            "wir erwarten (?:ihr|dein|euer) (?:fahrzeug|auto)",
            "we(?:'re| are)? expect(?:ing)? your (?:car|vehicle)",
        ) +
        listOf("nous attendons votre (?:véhicule|voiture)", "aspettiamo la (?:sua|tua) (?:auto|vettura|macchina)")

/** "We'd like to invite you to an interview", not to a sale. */
private val INVITING =
    listOf(
        "plaisir de vous (?:inviter|convier) à un (?:entretien|rendez-vous)",
        "freuen uns,? (?:sie|dich|euch) zu (?:einem|zum) (?:\\p{L}{1,12} )?\\p{L}{0,14}(?:gespräch|termin)",
        "piacere di (?:invitarla|invitarti) (?:a|per) un (?:colloquio|incontro)",
        "invite you (?:to|for) (?:an? )?(?:\\p{L}{1,12} )?(?:interview|meeting|consultation)",
        "laden (?:wir )?(?:sie|dich|euch) (?:gerne )?(?:zu einem|zum) " +
            "(?:\\p{L}{1,12} )?\\p{L}{0,14}(?:gespräch|termin|kennenlernen)(?: ein)?",
        "nous vous (?:invitons|convions) à un (?:entretien|rendez-vous)(?: \\p{L}{1,12})?",
        "(?:la|ti|vi) (?:invitiamo|convochiamo) (?:a|per) un (?:colloquio|incontro)(?: \\p{L}{1,12})?",
    )

/** "Bella is booked in for her booster on": somebody is down for a day, whoever the line names. */
private val DOWN_FOR =
    listOf("(?:is|are) booked in(?: for [^.!?,;:\\d]{1,40} on)?") +
        listOf("(?:ist|sind) (?:bei uns )?(?:eingetragen|angemeldet|vorgemerkt) (?:für|am)") +
        listOf("(?:est|sont) (?:inscrite?s?|attendue?s?) (?:pour )?le") +
        listOf("(?:è|sono) (?:prenotat[oaie]|segnat[oaie]) (?:per )?il")

private val INVITATIONS = overlappingWords(EXPECTING + INVITING)
private val DOWN = overlappingWords(DOWN_FOR)

/** The invitations on this line, which need a time of day beside their date. */
internal fun DateLine.invitationCues(): List<Cue> =
    cues(DateKind.Event, INVITATIONS, Need.Invitation) +
        cues(DateKind.Event, DOWN, Need.Invitation).filterNot { speaksOfParcels(sentenceText(it.range)) }

private val HOME =
    wholeWords(
        listOf("bei (?:ihnen|dir|euch) (?:vorbei|zu ?hause)", "zu (?:ihnen|dir|euch) nach hause") +
            listOf("(?:at|to) your (?:property|home|house|address|premises)", "à (?:votre|ton) domicile") +
            listOf("chez (?:vous|toi)", "a casa (?:tua|sua|vostra)", "da (?:te|voi)") +
            listOf("(?:al|presso il) (?:suo|tuo|vostro) domicilio", "presso la (?:sua|tua|vostra) abitazione"),
    )
private val COMES =
    wholeWords(
        listOf("come", "comes", "call", "calls", "visit", "visits", "attend", "drop by", "kommt", "kommen") +
            listOf("vorbeikommt", "vorbeikommen", "besucht", "passera", "passeront", "viendra", "viendront") +
            listOf("interviendra", "verrà", "verranno", "passerà", "passeranno"),
    )

/** A parcel that comes to the door is a delivery, whoever carries it. */
private val CARRIER = wholeWords(listOf("driver", "courier", "fahrer", "kurier", "chauffeur", "corriere"))

/** The days on which a sentence of this line sends somebody to the reader's home. */
internal fun DateLine.homeMentions(context: SourceContext): List<Mention> =
    if (!HOME.containsMatchIn(folded)) {
        emptyList()
    } else {
        dates.indices.filterNot(::crowded).mapNotNull { homeMention(dates[it], context) }
    }

private fun DateLine.homeMention(
    date: WrittenDate,
    context: SourceContext,
): Mention? {
    val around = sentence(date.range)
    val sentence = folded.substring(around)
    val place = HOME.find(sentence)?.range
    val comes = place != null && COMES.containsMatchIn(sentence) && isSettledVisit(sentence)
    if (!comes || isADelivery("${context.subject} $sentence")) return null
    val cue = Cue(DateKind.Event, around.first + place.first..around.first + place.last)
    return mention(
        date,
        cue,
        cue.range.first > date.range.first,
        context,
    ).takeUnless { isStartOrLimit(date, cue.range) }
}

/** Whether [sentence], folded, names a visit that is neither off nor only proposed. */
internal fun isSettledVisit(sentence: String): Boolean = nothingIsOff(sentence) && !PROPOSED.containsMatchIn(sentence)

private val PROPOSED =
    Regex(
        """\?|(?<![\p{L}])(?:can|could|may|might|would you like|kann|konnen|konnte|konnten|peut|pouvons|""" +
            """pouvez|puo|possiamo|potremmo|potete)(?![\p{L}])""",
    )

private fun isADelivery(words: String): Boolean = speaksOfParcels(words) || CARRIER.containsMatchIn(words)
