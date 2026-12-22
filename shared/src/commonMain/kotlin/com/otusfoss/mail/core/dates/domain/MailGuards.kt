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

private fun saysCalledOff(sentence: String): Boolean {
    val words = if (VISIT.containsMatchIn(sentence)) sentence else PLACE_MOVED.replace(sentence, " ")
    val off =
        CALLED_OFF.containsMatchIn(words) ||
            OFF_ALONE.matches(words) ||
            (MUST.containsMatchIn(words) && SORRY.containsMatchIn(words)) ||
            doesNotHappen(words)
    return off && !isHouseRule(words)
}

/**
 * What a sender says will happen to anyone's appointment or plan says nothing about this one. A
 * sentence that opens by saying this one was cancelled is no rule, whatever follows.
 */
private fun isHouseRule(sentence: String): Boolean =
    IN_CASE.containsMatchIn(sentence) ||
        (
            !THIS_WAS_CANCELLED.containsMatchIn(sentence) &&
                (HOW_TO_CANCEL.containsMatchIn(sentence) || HOUSE_RULE.containsMatchIn(sentence))
        )

/** "entfällt" also speaks of a fee, so it counts only beside a word for the visit. */
private fun doesNotHappen(sentence: String): Boolean =
    UNCONFIRMED.containsMatchIn(sentence) ||
        (VISIT.containsMatchIn(sentence) && NO_SHOW.containsMatchIn(sentence))

private fun callsOff(title: String): Boolean =
    OFF_WORDS.containsMatchIn(PLACE_MOVED.replace(title.replace("free cancellation", ""), " "))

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

/** "Your appointment on Friday was cancelled", "we have cancelled your booking". */
private val THIS_WAS_CANCELLED =
    Regex(
        """^(?:(?:unfortunately|sorry|leider|malheureusement|purtroppo),? )?""" +
            """(?:(?:your|ihre?|dein[e]?|votre|il (?:tuo|suo)) [^,]{0,60}?""" +
            """(?<![\p{L}])(?:has been|have been|was|wurde|a été|a ete|è stat[oa]|e stat[oa]) [^,]{0,30}?""" +
            """(?<![\p{L}])(?:cancell?ed|abgesagt|storniert|annulee?|annullat[oa]|disdett[oa])|""" +
            """(?:[^,]{0,60}, )?we(?: have|'ve)? cancell?ed your)""",
    )

private const val DROPPED =
    """[^.!?]{0,60}?(?<![\p{L}])(?:abgesagt|absagen|storniert|stornieren|verschoben|verschieben)(?![\p{L}])"""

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
                listOf("we(?: have|'ve)? (?:cancell?ed|moved|rescheduled|postponed) your") +
                listOf("received your cancellation", "ihre absage erhalten", "bien reçu votre annulation") +
                listOf("ricevuto la tua disdetta", "ricevuto la sua disdetta") +
                listOf("a été (?:annulée?|reportée?|déplacée?)", "est (?:annulée?|reportée?)") +
                listOf("(?:è|è stat[oa]) (?:annullat[oa]|rinviat[oa]|spostat[oa]|disdett[oa]|cancellat[oa])"),
        ).pattern + """|(?<![\p{L}])(?:wurde|ist|wird)(?![\p{L}])$DROPPED""",
    )

/** "muss abgesagt werden" is a rule of the house; with "leider" it is about this visit. */
private val MUST = Regex("""(?<![\p{L}])(?:muss|musste|mussen|mussten)(?![\p{L}])$DROPPED""")
private val SORRY = wholeWords(listOf("leider"))

/** A rule for every visit: how long before, what happens after. A German one may open with its verb. */
private val HOUSE_RULE =
    Regex(
        wholeWords(
            listOf("24 stunden", "hours?", "stunden", "vorher", "im voraus", "notice", "any", "once", "after") +
                listOf("less than", "si le", "si la", "si l'\\p{L}{0,20}", "se l'\\p{L}{0,20}"),
        ).pattern +
            """|^(?:mussen|konnen|wird|werden|mochten|sollten|sollte|muss|kann|konnt|kommen|sind|ist|haben|hat) """,
    )

/** A practice or an office that moved, which is no moved appointment. */
private val PLACE_MOVED =
    Regex(
        """(?<![\p{L}])(?:(?:practice|office|clinic|surgery|praxis|buro|cabinet|studio|ufficio)""" +
            """(?: (?:has|have|is|wurde|ist|a|s'est|si))?(?: (?:been|ete|e))? """ +
            """(?:moved|moving|umgezogen|verlegt|demenage|transfere|trasferit[oa])|""" +
            """we(?: have|'ve)? moved(?! your| the)|wir sind umgezogen)(?![\p{L}])""",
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
            listOf("behandlung", "rendez-vous", "réservation", "séance", "appuntamento", "prenotazione") +
            listOf("appointment", "visit", "reservation", "booking"),
    )
private val NO_SHOW =
    Regex(
        """(?<![\p{L}])(?:entfallt|findet(?: leider)? nicht statt|fallt(?: [^ .!?]{1,20}){0,4} aus|""" +
            """n'aura(?:it)? pas lieu|non avra luogo|non si terra)(?![\p{L}])""",
    )

/** What a list's mail must speak of in its subject to give a deadline. */
private val LIST_TOPIC =
    wholeWords(
        listOf("bills?", "invoices?", "statements?", "payments?", "renewals?", "renews?", "subscriptions?") +
            listOf("memberships?", "trial", "\\p{L}{0,20}rechnung(?:en)?", "\\p{L}{0,20}abrechnung(?:en)?") +
            listOf("kontoauszug", "\\p{L}{0,20}zahlung(?:en)?", "\\p{L}{0,20}verlängerung", "verlängert") +
            listOf("\\p{L}{0,20}abo", "\\p{L}{0,20}abonnement", "mitgliedschaft", "testphase", "testzeitraum") +
            listOf("probeabo", "zahlungserinnerung", "mahnung", "factures?", "relevé", "paiements?") +
            listOf("renouvellement", "adhésion", "essai", "fattur[ae]", "bollett[ae]", "estratto conto") +
            listOf("pagament[oi]", "rinnovo", "abbonamento", "iscrizione", "prova gratuita"),
    )
