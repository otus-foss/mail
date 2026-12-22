package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * What a reader takes as called off without a sentence that says "is cancelled": the sender says they
 * must call it off, or cannot keep it, or that the booked thing had to go. The words between do not
 * matter. A reader who must or may cancel, a possibility, a rule and somebody else's visit are none.
 */

/** Whether this folded sentence states one of these three. */
internal fun saysSenderCallsOff(sentence: String): Boolean =
    !NOT_THIS_ONE.containsMatchIn(sentence) &&
        (saysMustCallOff(sentence) || saysCannotKeep(sentence) || saysHadToGo(sentence))

/** "We cannot see you": it does not take place, so booking data is wrong too. */
internal fun saysCannotKeep(sentence: String): Boolean =
    (namesABooking(sentence) || TAKES_YOU.containsMatchIn(sentence)) &&
        statesOne(sentence, CANNOT, germanSender = CANNOT_GERMAN)

private fun saysMustCallOff(sentence: String): Boolean =
    namesWhatToCall(sentence) &&
        statesOne(sentence, MUST_CALL, germanSender = MUST_CALL_GERMAN)

private fun namesWhatToCall(sentence: String): Boolean =
    namesABooking(sentence) || OUR_MEETING.containsMatchIn(sentence) || ENDS_WITH_THE_VERB.containsMatchIn(sentence)

/** "Your appointment has had to be cancelled": the visit is the subject. */
private fun saysHadToGo(sentence: String): Boolean =
    namesABooking(sentence) &&
        !A_RULE_FOR_THE_READER.containsMatchIn(sentence) &&
        HAD_TO_GO.findAll(sentence).any { sentence.states(it.factRange()) }

/**
 * Whether the sentence states a match of [pattern], or of [germanSender] with "wir" or "ich" in it:
 * German puts the sender anywhere, so it is looked for apart from the verb.
 */
private fun statesOne(
    sentence: String,
    pattern: Regex,
    germanSender: Regex,
): Boolean {
    val german = if (GERMAN_SENDER.containsMatchIn(sentence)) germanSender.findAll(sentence) else emptySequence()
    return (pattern.findAll(sentence) + german).any { sentence.states(it.factRange()) }
}

/** The first group, which runs from the modal to the verb and leaves the subject out. */
private fun MatchResult.factRange(): IntRange {
    val fact = groups.drop(1).firstNotNullOf { it }.value
    val start = range.first + value.indexOf(fact)
    return start until start + fact.length
}

/** Words of one sentence, lazily. The dot in "27. Januar" ends none. */
private const val GAP = """(?:[^.!?]|(?<=\d)\.){0,60}?(?<![\p{L}])"""

private const val ADVERBS = """(?: (?:\p{L}{2,14}ly|also|now|therefore|will|shall|have|had|are|am|was|were))"""
private const val SENDER = """(?:we|i)(?:'ll|'ve|'re|'m)?$ADVERBS{0,3}? """

private const val EN_MUST =
    """(?:must|have to|had to|having to|need to|needed to|(?:forced|obliged|compelled) to|going to have to|""" +
        """regret (?:having )?to)"""

/** What may be kept or moved, right after the verb: not "move the sofa" or "see your payment". */
private const val THE_VISIT =
    """(?= (?:your|our|the|this|today's|tomorrow's) (?:[\p{L}\d'-]{1,14} ){0,2}?""" +
        """(?:appointment|booking|reservation|class|lesson|session|visit|meeting|table|interview|consultation|""" +
        """viewing|show|concert|event|course))"""
private const val EN_CALL = """(?:cancel|postpone|reschedule|rearrange|call off|push back|cancelling|move$THE_VISIT)"""
private const val FR_SENDER = """(?:nous (?:nous )?|je |j')"""
private const val FR_MUST =
    """(?:devons|devrons|avons dû|ai dû|dois|devrai|regrettons (?:de devoir|d'avoir à)|""" +
        """(?:sommes|suis|voyons)(?: \p{L}{1,14}){0,2}? (?:contraint|obligé|forcé)e?s? (?:de |d'))"""
private const val FR_CALL = """(?:annuler|reporter|déplacer|supprimer|décaler)"""
private const val IT_MUST =
    """(?:dobbiamo|devo|abbiamo dovuto|ho dovuto|""" +
        """(?:siamo|sono|ci vediamo|mi vedo)(?: \p{L}{1,14}){0,2}? (?:costrett|obbligat)[oiae] ad? )"""
private const val IT_CALL = """(?:annullare|disdire|cancellare|rimandare|rinviare|spostare)"""

/** "Müssen Sie" asks the reader. */
private const val DE_MUST =
    """(?:(?:muss|müssen|musste|mussten)(?! sie(?![\p{L}]))|(?:sehen uns|sind)(?: \p{L}{2,14}){0,2}? gezwungen)"""
private const val DE_CALL =
    """(?:absagen|abzusagen|stornieren|verschieben|streichen|verlegen|annullieren|canceln|ausfallen lassen)"""

private val MUST_CALL =
    foldedRegex(
        """(?<![\p{L}])(?:$SENDER($EN_MUST(?![\p{L}])$GAP$EN_CALL)|""" +
            """(?:sorry|regret) (to have to $EN_CALL)|""" +
            """$FR_SENDER($FR_MUST$GAP$FR_CALL)|($IT_MUST$GAP$IT_CALL))(?![\p{L}])""",
    )

/** No negation may stand between the two: "wir müssen den Termin nicht absagen". */
private val MUST_CALL_GERMAN =
    foldedRegex(
        """(?<![\p{L}])(?:($DE_MUST(?![\p{L}])(?:(?!nicht |kein)(?:[^.!?]|(?<=\d)\.)){0,60}?(?<![\p{L}])$DE_CALL)|""" +
            """($DE_CALL (?:muss|müssen|musste|mussten)))(?![\p{L}])""",
    )

private const val EN_CANNOT =
    """(?:cannot|can't|can not|can no longer|unable to|not able to|won't be able to|will not be able to|""" +
        """no longer able to)"""

private val CANNOT =
    foldedRegex(
        """(?<![\p{L}])(?:$SENDER($EN_CANNOT (?:see you|(?:keep|hold|honou?r|make|attend)$THE_VISIT))|""" +
            """$FR_SENDER((?:ne (?:pouvons|pourrons|peux|pourrai)|(?:sommes|suis) dans l'impossibilité de)""" +
            """(?: \p{L}{1,14}){0,2}? (?:maintenir|assurer|honorer|vous recevoir))|""" +
            """(non (?:possiamo|posso|potremo|potrò|riusciamo a|riesco a)(?: \p{L}{1,14}){0,2}? """ +
            """(?:rispettare|mantenere|riceverla|riceverti|ricevere|vederla|vederti)))(?![\p{L}])""",
    )

private const val DE_KEEP = """(?:wahrnehmen|einhalten|durchführen|anbieten|empfangen|behandeln|bedienen)"""
private val CANNOT_GERMAN =
    foldedRegex(
        """(?<![\p{L}])(?:((?:kann|können|konnte|konnten)(?! sie(?![\p{L}]))${GAP}nicht$GAP$DE_KEEP)|""" +
            """(nicht (?:mehr )?$DE_KEEP (?:kann|können|konnte|konnten)))(?![\p{L}])""",
    )

private val GERMAN_SENDER = foldedRegex("""(?<![\p{L}])(?:wir|ich)(?![\p{L}])""")

/** What a sentence without a word for the visit does to the reader: "we can't see you". */
private val TAKES_YOU =
    foldedRegex(
        """(?<![\p{L}])(?:see you(?! go(?![\p{L}]))|vous recevoir|riceverla|riceverti|vederla|vederti|""" +
            """(?:sie|dich|euch)(?![\p{L}])[^.!?]{0,40}?(?:empfangen|behandeln|bedienen))(?![\p{L}])""",
    )

/** A meeting is a visit when it is the sender's and the reader's: "our meeting". */
internal val OUR_MEETING =
    foldedRegex(
        """(?<![\p{L}])(?:our|your|unser\p{L}{0,2}|notre|votre|nostr[oa]) """ +
            """(?:meeting|treffen|besprechung|réunion|incontro|riunione)(?![\p{L}])""",
    )

/** "We have to cancel.", with no object, is about what the mail is about. */
private val ENDS_WITH_THE_VERB =
    foldedRegex("""(?<![\p{L}])(?:cancel|postpone|reschedule|absagen|annuler|annullare|disdire) ?(?:[.!,]|$)""")

private const val GONE_EN = """(?:cancell?ed|postponed|rescheduled|moved|called off|pushed back)"""
private const val GONE_DE = """(?:abgesagt|verschoben|storniert|gestrichen|verlegt)"""

private val HAD_TO_GO =
    foldedRegex(
        """(?<![\p{L}])(?:((?:had to|will have to|has to|have to|must|needs? to) be(?: \p{L}{2,14}ly)? $GONE_EN)|""" +
            """((?:muss|müssen|musste|mussten)(?! sie(?![\p{L}]))$GAP(?:$GONE_DE werden|ausfallen))|""" +
            """($GONE_DE werden (?:muss|musste|müssen|mussten))|""" +
            """((?:a dû|ont dû|doit|doivent|devra|devront)(?: \p{L}{2,14}ment)? être(?: \p{L}{2,14}ment)? """ +
            """(?:annulée?s?|reportée?s?|déplacée?s?|supprimée?s?))|""" +
            """((?:ha dovuto essere|hanno dovuto essere|deve essere|dovrà essere)(?: \p{L}{2,14}mente)? """ +
            """(?:annullat|rinviat|spostat|disdett|cancellat)[oaie]))(?![\p{L}])""",
    )

/** By when the reader has to do it, or in which case, makes it a rule of the house. */
private val A_RULE_FOR_THE_READER =
    foldedRegex(
        """(?<![\p{L}])(?:spätestens|am vortag|no later than|au plus tard|entro|(?:wenn|falls) (?:sie|du)|""" +
            """if you|si (?:vous|tu))(?![\p{L}])""",
    )

private const val SOMEBODY = """(?:herrn?|frau|mr\.?|mrs\.?|ms\.?|m\.|mme|monsieur|madame|signora?|sig\.(?:ra)?)"""

/**
 * A condition that only the word order or the verb shows, a habit, a rule with its notice, and the
 * visit of somebody else.
 */
private val NOT_THIS_ONE =
    foldedRegex(
        """^ ?(?:muss|müssen|musste|mussten) (?:wir|ich|sie)(?![\p{L}])|""" +
            """(?<![\p{L}])(?:(?:should|were) (?:we|i)|""" +
            """se (?:non )?(?:dobbiamo|devo|dovremo|possiamo|posso|potremo)|""" +
            """sometimes|occasionally|""" +
            // What it takes to keep the visit.
            """(?:without|ohne|sans|senza) (?:a |an |your |eine |ein |un |une )?(?:deposit|payment|confirmation|""" +
            """referral|anzahlung|zahlung|bestätigung|acompte|paiement|acconto|pagamento|conferma)|""" +
            """(?:more|longer) than \d{1,3}|länger als \d{1,3}|""" +
            """from time to time|manchmal|gelegentlich|parfois|a volte|talvolta|""" +
            """vorher|im voraus|rechtzeitig|bei verhinderung|in advance|beforehand|at least|à l'avance|au moins|""" +
            """con anticipo|di anticipo|d'anticipo|almeno|telefonisch|schriftlich|by (?:phone|telephone)|""" +
            """in writing|\d{1,3} (?:hours|stunden|heures|ore)|""" +
            // An older one: "we are sorry your last appointment had to be cancelled".
            """(?:last|previous|letzte[rnms]?|vorherige[rnms]?|dernier|scorso) (?:appointment|booking|class|lesson|""" +
            """session|termin|kurs|rendez-vous|cours|appuntamento)|""" +
            """(?:rendez-vous précédent|appuntamento precedente)|""" +
            // Another's: "den Termin von Herrn Meier".
            """(?:von|of|de|di|del|della) $SOMEBODY|""" +
            // Asking the reader to cancel.
            """(?:we|i) (?:have|need) to (?:ask|remind)|bitten|vous demander|chiederl[ea]|chiederti)(?![\p{L}])""",
    )
