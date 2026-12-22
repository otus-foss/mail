package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.wholeWords

/**
 * The kinds a mail can have no date of, whatever its dates say: it says the bill is paid, the plan
 * is cancelled or the appointment is off. A mailing list has no events, and deadlines only under a
 * [subject] that speaks of one.
 */
internal fun ruledOut(
    subject: String,
    lines: List<DateLine>,
    fromList: Boolean,
): Set<DateKind> {
    val title = subject.folded()
    val sentences = lines.flatMap { it.sentences() }
    return buildSet {
        if (RECEIPT.containsMatchIn(title) || sentences.any(::saysPaid)) add(DateKind.Due)
        if (sentences.any(::saysEnded)) addAll(listOf(DateKind.Renewal, DateKind.TrialEnd))
        if (sentences.any(::saysPlanEnds)) add(DateKind.Renewal)
        if (callsOff(title) || sentences.any(::saysCalledOff)) add(DateKind.Event)
        if (fromList) add(DateKind.Event)
        if (fromList && !LIST_TOPIC.containsMatchIn(title)) addAll(DateKind.entries)
    }
}

/** A reminder's "if you have already paid" says nothing, and neither does "has not been paid". */
private fun saysPaid(sentence: String): Boolean =
    !CONDITION.containsMatchIn(sentence) &&
        PAID.findAll(sentence).any { paid ->
            !NEGATION.containsMatchIn(sentence.substring(maxOf(0, paid.range.first - NEGATION_REACH), paid.range.first))
        }

private fun saysEnded(sentence: String): Boolean =
    ENDED.containsMatchIn(sentence) && !CONDITION.containsMatchIn(sentence) && !HOW_TO_CANCEL.containsMatchIn(sentence)

private fun saysPlanEnds(sentence: String): Boolean =
    PLAN_ENDS.containsMatchIn(sentence) && !CONDITION.containsMatchIn(sentence)

private fun saysCalledOff(sentence: String): Boolean =
    (CALLED_OFF.containsMatchIn(sentence) || OFF_ALONE.matches(sentence) || doesNotHappen(sentence)) &&
        !CONDITION.containsMatchIn(sentence) &&
        !HOW_TO_CANCEL.containsMatchIn(sentence)

/** "entfällt" also speaks of a fee, so it counts only beside a word for the visit. */
private fun doesNotHappen(sentence: String): Boolean =
    UNCONFIRMED.containsMatchIn(sentence) ||
        (VISIT.containsMatchIn(sentence) && NO_SHOW.containsMatchIn(sentence))

private fun callsOff(title: String): Boolean = OFF_WORDS.containsMatchIn(title.replace("free cancellation", ""))

private const val NEGATION_REACH = 30

private val PAID =
    wholeWords(
        listOf("has been paid", "was paid", "paid on", "paid in full", "payment received") +
            listOf("we received your payment", "we have received your payment", "thank you for your payment") +
            listOf("wurde bezahlt", "ist bezahlt", "bezahlt am", "zahlung erhalten", "zahlungseingang") +
            listOf("zahlungsbestätigung", "vielen dank für ihre zahlung", "quittung") +
            listOf("a été payée?", "paiement reçu", "confirmation de paiement", "merci pour votre paiement") +
            listOf("è stat[ao] pagat[ao]", "pagamento ricevuto", "conferma di pagamento", "ricevuta di pagamento"),
    )
private val RECEIPT =
    wholeWords(
        listOf("receipt", "payment confirmation", "zahlungsbestätigung", "quittung", "confirmation de paiement") +
            listOf("conferma di pagamento", "ricevuta di pagamento"),
    )
private val CONDITION =
    wholeWords(
        listOf("if", "unless", "in case", "should you", "should your", "falls", "sofern", "sollten?", "wenn") +
            listOf("si vous", "si votre", "se hai", "se ha", "se avete", "se la", "se il", "qualora"),
    )
private val NEGATION =
    Regex("""(?<![\p{L}])(?:no|not|kein\p{L}{0,2}|nicht|pas|aucune?|non|nessun[oa]?|never)(?![\p{L}])|n't""")

private val ENDED =
    wholeWords(
        listOf("will not renew", "won't renew", "will not be renewed", "no longer renews?") +
            listOf("(?:has|have) been cancell?ed", "wurde gekündigt", "wird nicht verlängert") +
            listOf("a été résiliée?", "ne sera pas renouvelée?", "è stat[ao] disdett[ao]", "non si rinnoverà"),
    )
private val HOW_TO_CANCEL =
    wholeWords(
        listOf("can cancel", "may cancel", "to cancel", "cancel any ?time", "cancel before", "cancel at any time") +
            listOf("can be (?:moved|cancell?ed|rescheduled)", "kündigen", "stornieren können", "pouvez résilier") +
            listOf("pouvez annuler", "puoi disdire", "può disdire", "puoi annullare"),
    )

/** "Your plan ends on 29 January" names no renewal; a trial that ends is its own kind. */
private val PLAN_ENDS =
    Regex(
        """(?<![\p{L}])(?:plan|subscription|membership|contract|licen[cs]e|abo|abonnement|vertrag|mitgliedschaft|""" +
            """lizenz|tarif)(?: [^ ]{1,20}){0,2} (?:ends on|will end on|endet am)(?![\p{L}])""",
    )

private val OFF_WORDS =
    wholeWords(
        listOf("cancell?ed", "cancellation", "moved", "rescheduled", "postponed", "abgesagt", "absage") +
            listOf("storniert", "stornierung", "verschoben", "annulée?", "annulation", "reportée?") +
            listOf("annullat[oa]", "annullamento", "rinviat[oa]", "spostat[oa]") +
            listOf("\\p{L}{0,12}verschiebung", "\\p{L}{0,12}absage", "\\p{L}{0,12}stornierung"),
    )
private val OFF_ALONE =
    Regex(
        """(?:cancell?ed|rescheduled|postponed|abgesagt|storniert|verschoben|annulee?|annullat[oa]|disdett[oa])[.!]?""",
    )
private val CALLED_OFF =
    Regex(
        wholeWords(
            listOf("(?:was|is|got)(?: \\p{L}{1,14})? (?:cancell?ed|moved|rescheduled|postponed|called off)") +
                listOf("(?:has|have)(?: \\p{L}{1,14})? been (?:cancell?ed|moved|rescheduled|postponed|called off)") +
                listOf("(?:had|have) to (?:cancel|move|reschedule|postpone)", "müssen(?: wir)? leider absagen") +
                listOf("a été (?:annulée?|reportée?|déplacée?)", "est (?:annulée?|reportée?)") +
                listOf("(?:è|è stat[oa]) (?:annullat[oa]|rinviat[oa]|spostat[oa]|disdett[oa]|cancellat[oa])"),
        ).pattern + """|(?<![\p{L}])(?:wurde|ist|wird|muss|musste|mussen|mussten)(?![\p{L}])[^.!?]{0,60}?""" +
            """(?<![\p{L}])(?:abgesagt|absagen|storniert|stornieren|verschoben|verschieben)(?![\p{L}])""",
    )

private val UNCONFIRMED =
    Regex(
        """(?:(?<![\p{L}])(?:not|cannot|nicht|pas|non)|n't)""" +
            """(?: (?:yet|be|been|pu|etre|ete|encore|e|ancora|stat[oa])){0,3}""" +
            """ (?:confirmed|bestatigt|confirmee?|confermat[oa])(?![\p{L}])""",
    )
private val VISIT =
    wholeWords(
        listOf("termin", "\\p{L}{0,20}termin", "kurs", "veranstaltung", "reservierung", "buchung", "sitzung") +
            listOf("behandlung", "rendez-vous", "réservation", "séance", "appuntamento", "prenotazione"),
    )
private val NO_SHOW =
    Regex(
        """(?<![\p{L}])(?:entfallt|findet(?: leider)? nicht statt|fallt(?: [^ .!?]{1,20}){0,4} aus|""" +
            """n'aura(?:it)? pas lieu|non avra luogo|non si terra)(?![\p{L}])""",
    )

/** What a list's mail must speak of in its subject to give a deadline. */
private val LIST_TOPIC =
    wholeWords(
        listOf("bill", "invoice", "statement", "payment", "renewal", "renews?", "subscription", "membership") +
            listOf("trial", "\\p{L}{0,20}rechnung", "\\p{L}{0,20}abrechnung", "kontoauszug") +
            listOf("\\p{L}{0,20}zahlung", "\\p{L}{0,20}verlängerung", "verlängert", "\\p{L}{0,20}abo") +
            listOf("\\p{L}{0,20}abonnement", "mitgliedschaft", "testphase", "testzeitraum", "probeabo") +
            listOf("zahlungserinnerung", "mahnung", "facture", "relevé", "paiement", "renouvellement") +
            listOf("adhésion", "essai", "fattura", "bolletta", "estratto conto", "pagamento", "rinnovo") +
            listOf("abbonamento", "iscrizione", "prova gratuita"),
    )
