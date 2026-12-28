package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * A sentence that leaves open whether a visit, a bill or a plan still holds and names nothing instead,
 * as "we might have to move Thursday". A condition, a question, an offer or another thing leaves it.
 */

/** The kinds that one of the folded [sentences] leaves open. */
internal fun leftOpen(sentences: List<String>): Set<DateKind> =
    buildSet {
        sentences.forEach { sentence ->
            if (leavesTheVisitOpen(sentence)) add(DateKind.Event)
            addAll(deadlinesLeftOpen(sentence))
        }
    }

/** Whether the folded [sentence] leaves open that the visit takes place as it stands. */
internal fun leavesTheVisitOpen(sentence: String): Boolean {
    if (!DOUBT_STEMS.any { it in sentence }) return false
    val said = UNSURE_WHETHER.replace(sentence, "$1 ")
    return statesADoubt(said) &&
        !isARule(said) &&
        !isOfSomethingElse(said) &&
        !MOVES_A_THING.containsMatchIn(said) &&
        !MAY_COST.containsMatchIn(said) &&
        DOUBTS.any { doubt -> doubt.all { it.containsMatchIn(said) } }
}

/** Whether [text], folded, may hold a sentence that leaves a date open. */
internal fun mayLeaveOpen(text: String): Boolean = DOUBT_STEMS.any { it in text }

private fun deadlinesLeftOpen(sentence: String): List<DateKind> {
    // Most sentences hold none of the words, and judging whether one states anything costs more.
    if (!mayLeaveOpen(sentence)) return emptyList()
    val named =
        DEADLINE_DOUBTS.filter { it.first.all { part -> part.containsMatchIn(sentence) } }.map { it.second } +
            listOfNotNull(DateKind.Due.takeIf { saysTheBillIsWrong(sentence) })
    return named.takeIf { it.isNotEmpty() && statesADoubt(sentence) }.orEmpty()
}

private fun saysTheBillIsWrong(sentence: String): Boolean =
    BILL.containsMatchIn(sentence) && IS_WRONG.containsMatchIn(sentence) && !MONEY_SENT.containsMatchIn(sentence)

/** A question, a condition, an offer to the reader and a word for every one state nothing. */
private fun statesADoubt(sentence: String): Boolean =
    !sentence.endsWith('?') &&
        !sentence.isSupposed() &&
        !AN_OFFER.containsMatchIn(sentence) &&
        !READER_COULD.containsMatchIn(sentence) &&
        !NOW_AND_THEN.containsMatchIn(sentence) &&
        !IN_THAT_CASE.containsMatchIn(sentence) &&
        !MUST_STAY.containsMatchIn(sentence) &&
        !ANY_OF_THEM_MAY.containsMatchIn(sentence)

private fun words(pattern: String): Regex = foldedRegex("""(?<![\p{L}])(?:$pattern)(?![\p{L}])""")

/** "You could reschedule online" offers it. */
private val READER_COULD =
    words(
        """you (?:could|might)|(?:könnten|könntest) (?:sie|du)|(?:sie|du) (?:könnten|könntest)|""" +
            """vous pourriez|tu pourrais|potresti|potreste""",
    )

/** "Occasionally we might have to move appointments" is how things go, and no news of this one. */
private val NOW_AND_THEN =
    words(
        """occasionally|sometimes|from time to time|reserve the right|manchmal|gelegentlich|vorbehalten|""" +
            """parfois|à tout moment|a volte|talvolta|ci riserviamo""",
    )

/** "Patients who arrive late may be rescheduled" is of whoever does that, and no news of this visit. */
private val IN_THAT_CASE =
    words(
        """arriv(?:e|es|ing) late|late arrivals?|fail(?:ure|ing) to|no.shows|unconfirmed|""" +
            """missed (?:appointment|booking|visit|lesson|session)s?|(?:patients|guests|customers|clients|""" +
            """those|anyone) who|in an emergency|im notfall|""" +
            """(?:patienten|gäste|kunden), die|les (?:patients|clients) qui|i (?:pazienti|clienti) che""",
    )

/** "This appointment may not be rescheduled" forbids the change. */
private val MUST_STAY =
    words(
        """may not be $CALL_WORDS|(?:ne )?(?:peut|peuvent) (?:pas|plus) être|non (?:può|possono) (?:più )?essere|""" +
            """not be possible to|pas (?:être )?possible de|non (?:\p{L}{1,8} )?possibile (?:di |\p{L}+re )\p{L}+""",
    )

/** "Events may be cancelled" is of any of them, while "your lessons may be cancelled" is not. */
private val ANY_OF_THEM_MAY =
    words(
        """(?<!(?:your|ihre|eure|deine|vos|votre) )(?:appointments|events|classes|lessons|sessions|shows|""" +
            """flights|services|termine|veranstaltungen|kurse|les rendez-vous|les cours|gli appuntamenti|""" +
            """le lezioni) (?:may|might|could|can|können|könnten|peuvent|pourraient|possono|potrebbero)""",
    )

private const val UNSURE =
    """(?:not (?:yet )?(?:sure|certain)|unsure|(?:don't|do not) (?:yet )?know|no idea|""" +
        """wei(?:ß|ss) (?:noch )?nicht|(?:noch )?nicht (?:ganz )?sicher|pas (?:encore )?(?:sûre?|certaine?)|""" +
        """(?:ne )?sais pas(?: encore)?|non (?:sono |è )?(?:ancora )?(?:sicur[oa]|cert[oa])|non so(?: ancora)?)"""

/** "I'm not sure if Thursday works" supposes nothing, for all its "if". */
private val UNSURE_WHETHER = foldedRegex("""($UNSURE),? (?:if|whether|ob|si|se|que|che) """)

private val DOUBT =
    words(
        """might|$MAY_VERB|could|maybe|perhaps|possibly|vielleicht|eventuell|möglicherweise|womöglich|""" +
            """unter umständen|könnte[n]?|peut-être|il se peut|il se pourrait|risqu\p{L}{1,4}|pourrions|""" +
            """pourrait|forse|magari|potremmo|potrei|potrebbe|può darsi|rischi\p{L}{1,4}""",
    )

/** A day, or the visit by name, or "it". */
private val THIS_VISIT =
    words(
        """$NAMED_DAY|$CALLED_OFF_THING|(?:it|that|this) (?:still|will)|(?:es|das) noch|""" +
            """(?:it|this|that)(?= (?:works?|happens?))""",
    )

private val UNSURE_WORDS = words(UNSURE)

private val HOLDS =
    words(
        """works?|work out|going ahead|happen(?:ing)?|make it|manage|klappt|klappen|geht|passt|schaffen?|""" +
            """stattfinde[nt]|possible|tient|maintenue?|venir|va(?:da)?(?: ancora)? bene|riesco|riusciamo|""" +
            """possibile|avrà luogo|ci sar(?:ò|emo)""",
    )

/** Whoever would not be there or make it, or a day that would not do. "Not possible to move it" keeps the day. */
private val FAILS =
    words(
        """not (?:be possible(?! to )|work out|work for (?:me|us)|happen|go ahead|take place)|""" +
            """(?:geht|klappt) (?:\p{L}+ ){0,3}?nicht|nicht (?:klappen|gehen|stattfinden)|""" +
            """pas (?:être )?possible(?! de )|non (?:\p{L}{1,8} )?possibile(?! (?:di |\p{L}+re ))|""" +
            """(?:not|nicht|pas|non) (?:\p{L}{1,10} )?(?:make|manage|schaffen|pouvoir|riuscire)|""" +
            """be (?:away|off|out(?! of)|ill|sick|absent)|(?:away|absent) (?:on|that)|weg sein|nicht da sein|""" +
            """verhindert|absente?|assente|malat[oa]""",
    )

private val DOUBTFUL =
    words(
        """$NAMED_DAY (?:might|may) not (?:work|suit)|""" +
            """(?:looking|looks|is|seems) (?:\p{L}{1,10} )?(?:doubtful|uncertain|unlikely|shaky|up in the air)|""" +
            """(?:ist|bleibt|steht) (?:\p{L}{1,10} )?(?:fraglich|unsicher|in frage|auf der kippe)|""" +
            """(?:est|reste) (?:\p{L}{1,10} )?(?:incertaine?|compromise?)|(?:è|resta) (?:\p{L}{1,10} )?in forse""",
    )

/** As [CALLING], with the Italian "spostarlo" and a move that is not one of house. */
private val CHANGE =
    words(
        """$CALL_WORDS(?!(?<=mov(?:e|ed|ing)) """ +
            """(?:to (?:a|the|our|an?other|new|paperless)|into|indoors|outdoors|inside|outside))|""" +
            """(?:spostar|rimandar|annullar|rinviar|anticipar|posticipar|disdir)(?:l[oaie]|vi|ti)|""" +
            """reporter|déplacer|annuler|décaler|repousser|""" +
            """need(?: to find)? (?:a |an )?(?:new|another|different) (?:date|day|time|slot)""",
    )

/** "Cancelling may result in a fee" warns the reader, and what may happen is the fee. */
private val MAY_COST =
    words(
        """(?:may|might|could) (?:not )?(?:be (?:charged|billed|refunded)|""" +
            """(?:result in|lead to|incur|attract) (?:an? )?(?:\p{L}{1,12} )?(?:fee|charge))|""" +
            """(?:könnten?|unter umständen) (?:\p{L}{1,12} ){0,2}?(?:in rechnung|berechnet|verrechnet)|""" +
            """(?:pourrait|peut) (?:être (?:facturée?|remboursée?)|entraîner des frais)|""" +
            """(?:potrebbe|può) (?:essere (?:addebitat[oa]|rimborsat[oa])|comportare un costo)""",
    )

/** "We may ask you to move your car" moves no visit. */
private val MOVES_A_THING =
    words("""mov(?:e|ed|ing) (?:your|our) (?!(?:\p{L}+ ){0,2}?(?:$CALLED_OFF_THING|\p{L}*day(?![\p{L}])))\p{L}+""")

/** Each entry holds when all its parts stand in the sentence. */
private val DOUBTS =
    listOf(
        listOf(UNSURE_WORDS, HOLDS, THIS_VISIT),
        listOf(DOUBT, FAILS, THIS_VISIT),
        listOf(DOUBTFUL, THIS_VISIT),
        listOf(DOUBT, CHANGE, BY_THE_SENDER),
        listOf(DOUBT, CHANGE, THIS_VISIT),
    )

/** A bill by name, or as the new one that "it is wrong, you will get a new one" speaks of. */
private val BILL =
    words(
        """$BILL_NOUN|erhalten (?:in kürze )?eine neue|(?:recevrez|recevras) une nouvelle|ricever(?:à|ete) una nuova""",
    )

/** Money that was sent can be wrong while the bill it pays is right. */
private val MONEY_SENT =
    words("""payment|transfer|\p{L}{0,12}zahlung|überweisung|virement|paiement|bonifico|pagamento""")

private val TRIAL_NAMED = words("""(?:free )?trials?|testphase|testzeit\p{L}{0,6}|essai|prova""")

private val DATE_CHANGES =
    words(
        """date (?:may|might|could|will) change|""" +
            """(?:date|deadline) is (?:being )?(?:changed|changing|moved|reviewed)|""" +
            """(?:datum|termin|frist) (?:wird|kann sich|könnte sich) (?:noch )?(?:geändert|ändern)|""" +
            """date (?:va|peut|pourrait) (?:changer|être modifiée)|data (?:può|potrebbe) cambiare""",
    )

private val DUE_DATE_NAMED =
    words("""due date|payment date|fälligkeit\p{L}{0,6}|zahlungsfrist|échéance|scadenza""")

private val RENEWAL_NAMED = words("""renewal|renews?|verlängerung|renouvellement|rinnovo""")

private val IS_WRONG =
    words(
        """(?:is|may be|might be) (?:\p{L}{1,10} )?(?:wrong|incorrect|faulty)|fehlerhaft|""" +
            """(?:ist|sein) (?:\p{L}{1,10} )?falsch|(?:est|semble) (?:\p{L}{1,10} )?erronée?|""" +
            """(?:è|risulta) (?:\p{L}{1,10} )?(?:errat[oa]|sbagliat[oa])""",
    )

private val DO_NOT_PAY_YET =
    words(
        """(?:do not|don't) pay (?:(?:it|this|this invoice|the invoice|anything) )?(?:just )?yet|""" +
            """hold off (?:on )?paying|please hold off|noch nicht (?:be)?zahlen|noch nicht überweisen|""" +
            """ne (?:payez|réglez) pas (?:encore|tout de suite)|non (?:paghi|pagate|pagare) ancora""",
    )

private val REPLACED =
    words(
        // A new bill may be next month's, so only a corrected one replaces this one.
        """(?:corrected|revised) (?:invoice|bill) (?:follows|will follow|is on (?:its|the) way|to follow)|""" +
            """(?:we|i)(?:'ll| will) (?:send|issue)(?: you)? a (?:corrected|revised) (?:invoice|bill|one)|""" +
            """erhalten (?:in kürze )?eine korrigierte|(?:recevrez|recevras) une facture (?:rectifiée|corrigée)|""" +
            """ricever(?:à|ete) una fattura corretta""",
    )

private val TRIALS_GO_ON =
    words(
        """(?:we(?:'re| are| will|'ll)|wir|nous) (?:be )?(?:extending|extend|verlängern|prolongeons)|""" +
            """(?:stiamo prolungando|prolunghiamo)""",
    )

private val DEADLINE_DOUBTS =
    listOf(
        listOf(DO_NOT_PAY_YET) to DateKind.Due,
        listOf(REPLACED) to DateKind.Due,
        listOf(DUE_DATE_NAMED, DATE_CHANGES) to DateKind.Due,
        listOf(RENEWAL_NAMED, DATE_CHANGES) to DateKind.Renewal,
        listOf(TRIAL_NAMED, TRIALS_GO_ON) to DateKind.TrialEnd,
    )

private val DOUBT_STEMS =
    listOf("might", "may", "could", "maybe", "perhaps", "possibl", "vielleicht", "eventuell", "moglich", "womog") +
        listOf("umstand", "konnte", "peut", "pourr", "risqu", "forse", "magari", "potr", "puo", "rischi") +
        listOf("not ", "unsure", "don't", "no idea", "nicht", "pas ", "sais", "non ") +
        listOf("doubtful", "uncertain", "unlikely", "shaky", "in the air", "fraglich", "unsicher", "frage", "kippe") +
        listOf("incertain", "compromis", "in forse", "wrong", "incorrect", "faulty", "fehlerhaft", "falsch") +
        listOf("errone", "errat", "sbagliat", "hold off", "invoice", "bill", "rechnung", "facture", "fattura") +
        listOf("date", "datum", "termin", "frist", "data", "trial", "testphase", "testzeit", "essai", "prova") +
        listOf("deadline", "echeance", "scadenza", "fallig", "erhalten eine", "moeg", "koennte")
