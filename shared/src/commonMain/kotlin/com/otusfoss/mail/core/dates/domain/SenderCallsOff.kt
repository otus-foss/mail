package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.foldedRegex

/*
 * What a reader takes as called off without a sentence that says "is cancelled": the sender says they
 * must call it off, or cannot keep it, or that the booked thing had to go. The words between do not
 * matter. A reader who must or may cancel, a possibility, a rule and somebody else's visit are none.
 */

/** Whether this folded sentence states one of these three, or tells the reader to stay away. */
internal fun saysSenderCallsOff(sentence: String): Boolean {
    val said = ASKS_AFTERWARDS.replace(sentence, "")
    return !NOT_THIS_ONE.containsMatchIn(said) &&
        (saysMustCallOff(said) || saysCannotKeep(said) || saysHadToGo(said) || saysStayAway(said))
}

/** "Do not come on 11 March, we are closed". "Not by car" says how to get there, also when a car park is shut. */
private fun saysStayAway(sentence: String): Boolean =
    STAY_AWAY.containsMatchIn(sentence) &&
        CLOSED.containsMatchIn(sentence) &&
        !BY_CAR.containsMatchIn(sentence) &&
        !sentence.isSupposed()

private val BY_CAR =
    foldedRegex(
        """(?<![\p{L}])(?:by car|mit dem (?:auto|wagen|pkw)|en voiture|in (?:auto|macchina)|""" +
            """con (?:la (?:macchina|vostra auto|sua auto)|l'auto))(?![\p{L}])""",
    )

private val STAY_AWAY =
    foldedRegex(
        """(?<![\p{L}])(?:(?:do not|don't) (?:come|travel)|""" +
            """(?:kommen sie|komm) (?:(?:[^,.!?]|(?<=\d)\.){0,40}? )?nicht|""" +
            """ne venez pas|inutile de (?:vous deplacer|venir)|non (?:venga|venite|venire))(?![\p{L}])""",
    )

private val CLOSED =
    foldedRegex(
        """(?<![\p{L}])(?:we(?:'re| are| will be) closed|wir (?:haben|bleiben) (?:[^,.!?]{0,30}? )?""" +
            """(?:zu|geschlossen)|(?:ist|bleibt) (?:[\p{L}]{1,12} ){0,2}geschlossen|""" +
            """(?:sera|serons|sommes|est) (?:\p{L}{1,12} )?fermée?s?|""" +
            """(?:saremo|siamo|resteremo|sarà) (?:\p{L}{1,12} )?chius[oiae])(?![\p{L}])""",
    )

/** "I can't make tomorrow, could we do Friday?" states its first half. */
internal val ASKS_AFTERWARDS =
    foldedRegex(
        """, (?:so )?(?:can|could|shall|would|how about|is|does|können|könnten|kann|passt|geht|ginge|wäre|wollen|""" +
            """sollen|""" +
            """pouvons|pourrions|peut-on|est-ce|est-il|possiamo|potremmo|può|va bene)(?![\p{L}])[^,]*\?$""",
    )

private fun saysMustCallOff(sentence: String): Boolean =
    (
        MUST_CALL.findAll(sentence).filterNot { sentence.isForReaders(it) } +
            MUST_CALL_GERMAN.findAll(sentence).filter { sentence.hasGermanSender(it) }
    ).filter { sentence.states(it.factRange()) }
        .any { match ->
            val said = sentence.around(match.range)
            namesABooking(said) || namesOurs(said) || ENDS_WITH_THE_VERB.containsMatchIn(sentence)
        }

/** A visit without a word for one: "we can't see you", "our meeting", "tomorrow's walk". */
internal fun namesOurs(sentence: String): Boolean =
    TAKES_YOU.containsMatchIn(sentence.withDaysSpoken()) ||
        STAY_AWAY.containsMatchIn(sentence) || OUR_MEETING.containsMatchIn(sentence) ||
        BY_ITS_DAY.containsMatchIn(sentence)

/** "Your appointment has had to be cancelled": the visit is the subject. */
private fun saysHadToGo(sentence: String): Boolean =
    namesABooking(sentence) &&
        !A_RULE_FOR_THE_READER.containsMatchIn(sentence) &&
        HAD_TO_GO.findAll(sentence).any { sentence.states(it.factRange()) }

/**
 * Whether "wir" or "ich" stands in the clause of [match]: German puts the sender anywhere, but not into
 * the next clause: "Frau Keller musste absagen, darum haben wir Zeit".
 */
internal fun String.hasGermanSender(match: MatchResult): Boolean =
    GERMAN_SENDER.containsMatchIn(substring(clauseStart(match.range), match.range.last + 1))

/** The clause around [range]: "we need to move the car park, but your visit stays" moves no visit. */
internal fun String.around(range: IntRange): String =
    substring(clauseStart(range), indexOf(',', range.last).takeIf { it >= 0 } ?: length)

private fun String.clauseStart(range: IntRange): Int = lastIndexOf(',', range.first) + 1

/** The first group, which runs from the modal to the verb and leaves the subject out. */
internal fun MatchResult.factRange(): IntRange {
    val fact = groups.drop(1).firstNotNullOf { it }.value
    val start = range.first + value.indexOf(fact)
    return start until start + fact.length
}

/**
 * Lazily, words of one sentence up to a condition: "we have to charge you if you cancel". The dot in
 * "27. Januar" ends none.
 */
internal const val GAP =
    """(?:(?! (?:if|unless|when|wenn|falls|sofern|si|se) )$SAME_SENTENCE){0,60}?(?<![\p{L}])"""

private const val EN_MUST =
    """(?:must|have to|had to|having to|need to|needed to|got to|(?:forced|obliged|compelled) to|going to have to|""" +
        """regret (?:having )?to)"""

/** What may be kept or moved, right after the verb: not "move the sofa" or "see your payment". */
internal const val THE_VISIT =
    """(?= (?:your|our|the|this|today's|tomorrow's) (?:[\p{L}\d'-]{1,14} ){0,2}?""" +
        """(?:appointment|booking|reservation|class|lesson|session|visit|meeting|interview|consultation|""" +
        """viewing|show|concert|event|course))"""
private const val EN_CALL = """(?:cancel|postpone|reschedule|rearrange|call off|push back|cancelling|move$THE_VISIT)"""
private const val FR_SENDER = """(?:nous (?:nous )?|je |j')"""
private const val FR_MUST =
    """(?:devons|devrons|avons dû|ai dû|dois|devrai|regrettons (?:de devoir|d'avoir à)|""" +
        """(?:sommes|suis|voyons)(?: \p{L}{1,16}){0,2}? (?:(?:contraint|obligé|forcé)e?s? (?:de |d')|""" +
        """dans l'obligation (?:de |d')|(?:au regret|désolée?s?|navrée?s?) de devoir))"""
private const val FR_CALL = """(?:annuler|reporter|déplacer|supprimer|décaler)"""
private const val IT_MUST =
    """(?:dobbiamo|devo|abbiamo dovuto|ho dovuto|""" +
        """(?:siamo|sono|ci vediamo|mi vedo)(?: \p{L}{1,16}){0,2}? (?:(?:costrett|obbligat)[oiae] ad? |""" +
        """(?:spiacent|dolent|desolat)[oiae] di dover)|(?:ci|mi) dispiace(?: molto)? (?:di )?dover)"""
private const val IT_CALL = """(?:annullare|disdire|cancellare|rimandare|rinviare|spostare)"""

/** "Müssen Sie" asks the reader. */
private const val DE_MUST =
    """(?:(?:muss|müssen|musste|mussten)(?! sie(?![\p{L}]))|""" +
        """(?:sehen?(?: wir| ich)? (?:uns|mich)|sind|bin)(?: \p{L}{2,14}){0,2}? gezwungen)"""
private const val DE_CALL =
    """(?:absagen|abzusagen|stornieren|verschieben|streichen|verlegen|annullieren|canceln|ausfallen lassen)"""

private val MUST_CALL =
    foldedRegex(
        """(?<![\p{L}])(?:($EN_MUST(?![\p{L}])$GAP$EN_CALL)|""" +
            """(?:sorry|regret) (to have to $EN_CALL)|(?:bedauern?|leid)(?![\p{L}])$GAP($DE_CALL zu müssen)|""" +
            """$FR_SENDER($FR_MUST$GAP$FR_CALL)|($IT_MUST$GAP$IT_CALL))(?![\p{L}])""",
    )

/** No negation and no condition may stand between the two: "wir müssen den Termin nicht absagen". */
private val MUST_CALL_GERMAN =
    foldedRegex(
        """(?<![\p{L}])(?:($DE_MUST(?![\p{L}])(?:(?!nicht |kein|wenn |falls |sofern )(?:[^.!?]|""" +
            """(?<=\d)\.)){0,60}?(?<![\p{L}])$DE_CALL)|""" +
            """($DE_CALL (?:muss|müssen|musste|mussten)))(?![\p{L}])""",
    )

private val GERMAN_SENDER = foldedRegex("""(?<![\p{L}])(?:wir|ich)(?![\p{L}])""")

/** A meeting is a visit when it is the sender's and the reader's: "our meeting". */
private val OUR_MEETING =
    foldedRegex(
        """(?<![\p{L}])(?:our|your|unser\p{L}{0,2}|notre|votre|(?:il )?nostr[oa]) """ +
            """(?:meeting|lunch|dinner|treffen|besprechung|mittagessen|abendessen|réunion|déjeuner|dîner|""" +
            """incontro|riunione|pranzo|cena)(?![\p{L}])""",
    )

private val BY_ITS_DAY = foldedRegex("""(?<![\p{L}])$NAMED_DAY's(?![\p{L}])""")

/** "We have to cancel.", with no object, is about what the mail is about. */
private val ENDS_WITH_THE_VERB =
    foldedRegex(
        """(?<![\p{L}])(?:cancel|postpone|reschedule)(?: it)? ?(?:[.!]|$)|""" +
            """(?<![\p{L}])(?:absagen|abzusagen|annuler|reporter|annullare|disdire|rimandare|rinviare)""" +
            """ ?(?:[.!]|$)""",
    )

/** A verb for calling off or moving, wherever it stands and whoever is to do it. */
internal val A_CALL_OFF_VERB = foldedRegex("""(?<![\p{L}])(?:$EN_CALL|$DE_CALL|$FR_CALL|$IT_CALL)(?![\p{L}])""")

private const val GONE_EN = """(?:cancell?ed|postponed|rescheduled|moved|called off|pushed back|released)"""
private const val GONE_DE = """(?:abgesagt|verschoben|storniert|gestrichen|verlegt)"""

private val HAD_TO_GO =
    foldedRegex(
        """(?<![\p{L}])(?:((?:had to|will have to|has to|have to|must|needs? to) be(?: \p{L}{2,14}ly)? $GONE_EN)|""" +
            """((?:muss|müssen|musste|mussten)(?! sie(?![\p{L}]))$GAP(?:$GONE_DE werden|ausfallen|entfallen))|""" +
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

/**
 * A condition that only the word order or the verb shows, a habit, and a rule with its notice.
 */
internal val NOT_THIS_ONE =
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
            """con anticipo|di anticipo|d'anticipo|almeno|(?<!wie )telefonisch|schriftlich|by (?:phone|telephone)|""" +
            """in writing|\d{1,3} (?:hours|stunden|heures|ore)|""" +
            // Asking the reader to cancel.
            """(?:we|i) (?:have|need) to (?:ask|remind)|bitten|vous demander|chiederl[ea]|chiederti)(?![\p{L}])""",
    )
