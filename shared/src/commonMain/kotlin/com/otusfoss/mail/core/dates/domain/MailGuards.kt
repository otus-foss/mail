package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/**
 * The kinds a mail can have no date of, whatever its dates say: it says the bill is paid, the plan
 * is cancelled or the appointment is off. A mailing list has no events, and deadlines only under a
 * [title], the folded subject, that speaks of one.
 */
internal fun ruledOut(
    title: String,
    lines: List<DateLine>,
    fromList: Boolean,
    dueAhead: Boolean,
): Set<DateKind> {
    val sentences = lines.flatMap { it.sentences() }
    return buildSet {
        if (saysPaid(title, sentences, dueAhead)) add(DateKind.Due)
        if (sentences.any(::saysEnded)) addAll(listOf(DateKind.Renewal, DateKind.TrialEnd))
        if (sentences.any(::saysPlanEnds)) add(DateKind.Renewal)
        if (callsOff(title) || sentences.any(::saysCalledOff)) add(DateKind.Event)
        if (fromList) add(DateKind.Event)
        if (fromList && !LIST_TOPIC.containsMatchIn(title)) addAll(DateKind.entries)
    }
}

private fun saysEnded(sentence: String): Boolean = ENDED.containsMatchIn(sentence) && !isHouseRule(sentence)

private fun saysPlanEnds(sentence: String): Boolean =
    PLAN_ENDS.containsMatchIn(sentence) && !IN_CASE.containsMatchIn(sentence)

/** A sentence with one of these says what would happen, not what did. */
internal val IN_CASE =
    wholeWords(
        listOf("if", "unless", "in case", "should you", "should your", "falls", "sofern", "sollten?", "wenn") +
            listOf("si vous", "si votre", "se hai", "se ha", "se avete", "se la", "se il", "qualora"),
    )
private val ENDED =
    wholeWords(
        listOf("will not renew", "won't renew", "will not be renewed", "no longer renews?") +
            listOf("(?:has|have) been cancell?ed", "wurde gekündigt", "wird nicht verlängert") +
            listOf("a été résiliée?", "ne sera pas renouvelée?", "è stat[ao] disdett[ao]", "non si rinnoverà"),
    )

/** "Your plan ends on 29 January" names no renewal; a trial that ends is its own kind. */
private val PLAN_ENDS =
    Regex(
        """(?<![\p{L}])(?:plan|subscription|membership|contract|licen[cs]e|abo|abonnement|vertrag|mitgliedschaft|""" +
            """lizenz|tarif)(?: [^ ]{1,20}){0,2} (?:ends on|will end on|endet am)(?![\p{L}])""",
    )

/** What a list's mail must speak of in its subject to give a deadline. */
internal val LIST_TOPIC =
    wholeWords(
        listOf("bills?", "invoices?", "statements?", "payments?", "renewals?", "renews?", "subscriptions?") +
            listOf("memberships?", "trial", "\\p{L}{0,20}rechnung(?:en)?", "\\p{L}{0,20}abrechnung(?:en)?") +
            listOf("kontoauszug", "\\p{L}{0,20}zahlung(?:en)?", "\\p{L}{0,20}verlängerung", "verlängert") +
            listOf("\\p{L}{0,20}abo", "\\p{L}{0,20}abonnement", "mitgliedschaft", "testphase", "testzeitraum") +
            listOf("probeabo", "zahlungserinnerung", "mahnung", "factures?", "relevé", "paiements?") +
            listOf("renouvellement", "adhésion", "essai", "fattur[ae]", "bollett[ae]", "estratto conto") +
            listOf("pagament[oi]", "rinnovo", "abbonamento", "iscrizione", "prova gratuita"),
    )

/** What the subject of a mail with booking data speaks of; it says nothing about whether a date counts. */
internal val BOOKED_TOPIC =
    wholeWords(
        listOf("\\p{L}{0,20}tickets?", "bookings?", "booked", "reservations?", "reserved", "itinerary", "flights?") +
            listOf("trips?", "journey", "boarding", "check-?in", "appointments?", "stay", "confirmation", "confirmed") +
            listOf("\\p{L}{0,20}buchung(?:en)?", "gebucht", "\\p{L}{0,20}reservierung", "\\p{L}{0,20}bestätigung") +
            listOf("bestätigt", "\\p{L}{0,20}reise", "\\p{L}{0,20}flug", "\\p{L}{0,20}fahrt", "\\p{L}{0,20}termin") +
            listOf("aufenthalt", "billets?", "réservations?", "réservée?", "voyage", "vol", "séjour", "rendez-vous") +
            listOf("confirmée?", "bigliett[oi]", "prenotazion[ei]", "prenotat[oa]", "viaggio", "volo", "soggiorno") +
            listOf("appuntamento", "conferma", "confermat[oa]"),
    )
