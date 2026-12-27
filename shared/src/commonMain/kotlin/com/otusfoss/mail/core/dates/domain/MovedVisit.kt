package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/**
 * The new day a sentence gives a visit: "rescheduled to", "wir verschieben das Gespräch auf", "your new
 * appointment is". It counts beside the old day too, as in "from 9 to 16 February", where the columns
 * of a table would not.
 */
internal fun DateLine.movedMentions(context: SourceContext): List<Mention> =
    dates.mapNotNull { date -> movedCue(date, context)?.let { mention(date, it, follows = false, context) } }

private fun DateLine.movedCue(
    date: WrittenDate,
    context: SourceContext,
): Cue? {
    val around = sentence(date.range)
    val start = minOf(around.first, date.range.first)
    val head = folded.substring(start, date.range.first)
    val sentence = folded.substring(start, around.last + 1)
    val itself = namesTheVisitItself(head, sentence)
    val found =
        itself
            ?: MOVED_TO.find(head)
            ?: NOW_ON.find(head)
            ?: ON_THE.find(head)?.takeIf { movedAfter(date) }
            ?: return null
    val about = "${context.subject} $sentence"
    // "I'll come on Thursday instead and work late if that's all right": the doubt is about the second.
    // What stands before a colon is an answer: "Sì, si può fare: vi ho spostati a domenica".
    val said = sentence.substringAfterLast(": ")
    val doubt = if (itself == null) said else SECOND_THOUGHT.split(said, limit = 2).first()
    val settled =
        !UNSETTLED.containsMatchIn(doubt) &&
            (
                itself != null || VISIT_NOUN.containsMatchIn(about) || VISIT.containsMatchIn(about) ||
                    (keepsATime(date, sentence) && isTheReaders(sentence))
            ) &&
            !NO_VISIT.containsMatchIn(about) &&
            !isSomebodyElsesVisit(sentence)
    val range = start + found.range.first until date.range.first
    return Cue(DateKind.Event, range, anew = true).takeIf { settled }
}

/** The words before a new day that name the visit themselves, so that no noun for one has to stand by them. */
private fun namesTheVisitItself(
    head: String,
    sentence: String,
): MatchResult? =
    NEW_LABEL.find(head)?.takeUnless { A_PROPOSAL.containsMatchIn(head) }
        ?: MOVED_IT.find(head)
        ?: COMING_ON.find(head)?.takeIf { INSTEAD.containsMatchIn(sentence) }

/** Whether [words] leave a move open: a question, a "might" or a "not". */
internal fun leavesTheMoveOpen(words: String): Boolean = UNSETTLED.containsMatchIn(words)

/** German puts the verb behind the day: "auf den 28. Januar verschoben", "müssen wir … verschieben". */
private fun DateLine.movedAfter(date: WrittenDate): Boolean {
    val after = timeAfter(date.range.last)?.end ?: (date.range.last + 1)
    return MOVED_AFTER.matchesAt(folded, after) ||
        (MOVING_AFTER.matchesAt(folded, after) && WE_MUST.containsMatchIn(folded))
}

/** "We've moved your check", "we moved you", "spostiamo Pepe": the reader's, and no newsletter of the sender's. */
private fun isTheReaders(sentence: String): Boolean =
    (THE_READER.containsMatchIn(sentence) || A_NAME_MOVED.containsMatchIn(sentence)) && !namesAnotherThing(sentence)

/** A move to a time of day, or to the same one, is a move of an appointment. */
private fun DateLine.keepsATime(
    date: WrittenDate,
    sentence: String,
): Boolean = timeAfter(date.range.last) != null || SAME_TIME.containsMatchIn(sentence)

private val THE_READER =
    foldedRegex(
        """(?<![\p{L}])(?:your|you|ihre[mnr]?|sie|dich|euch|vous|votre|vi|ti|il suo|la sua|l'ho|l'abbiamo)""" +
            """(?![\p{L}])""",
    )

/** A bare name between the move and its new day. */
private val A_NAME_MOVED =
    foldedRegex("""(?<![\p{L}])(?:spostiamo|sposto|moved|moving|wir verschieben) \p{L}{2,20} (?:a|to|auf)(?![\p{L}])""")

private val SAME_TIME =
    foldedRegex("""same time|gleiche (?:zeit|uhrzeit)|wie immer um|même heure|stessa ora|sempre alle""")

/** What the sender does to a visit, in the present: "we are moving", "nous déplaçons", "spostiamo". */
private const val MOVING =
    """we(?:'re| are) (?:moving|rescheduling|postponing)|i(?:'m| am) (?:moving|rescheduling)|""" +
        """wir (?:verschieben|verlegen)|(?:verschieben|verlegen) wir|nous (?:deplacons|reportons|decalons)|""" +
        """je (?:deplace|reporte|decale)|spostiamo|rinviamo|anticipiamo|posticipiamo|sposto|rinvio"""

/** "We are moving your appointment", said of the visit itself and not of the sofa. */
internal val MOVING_YOURS =
    "(?:$MOVING) (?:your|the|ihren?|deinen?|den|das|votre|ton|il suo|il tuo)(?: \\p{L}{1,20})?? (?:${THING_PATTERN})" +
        "(?![^.!?]{0,40}? (?:not|nicht)(?![\\p{L}]))"

private val MOVED_TO =
    Regex(
        """(?<![\p{L}])(?:rescheduled|moved|postponed|changed|brought forward|put back|verlegt|verschoben|""" +
            """reportee?|repoussee?|deplacee?|avancee?|decalee?|""" +
            """spostat[oaie]|rinviat[oaie]|anticipat[oaie]|posticipat[oaie]|$MOVING)""" +
            """(?![\p{L}])[^!?;]{0,60}?(?<![\p{L}])(?:to|for|auf|au|al|a)(?: den| the)?,? (?:\p{L}{2,12},? )?$""",
    )

/** "Spostiamo a giovedì": nothing stands between the move and the day, so the mail's visit is meant. */
private val MOVED_IT =
    Regex(
        """(?<![\p{L}])(?:we(?:'re| are) (?:moving|rescheduling) it to|spostiamo a|rinviamo a|""" +
            """(?:wir verschieben|verschieben wir) auf)(?: den| the)?,? (?:\p{L}{2,12},? )?$""",
    )

private const val OF_YOURS =
    """ (?:for|für|pour|per) (?:your|our|ihre[nr]?|unsere[nr]?|deine[nr]?|votre|notre|(?:il|la) (?:suo|sua|tuo|""" +
        """tua)) """ +
        """\p{L}{3,20}"""

/** "Your new appointment is:", "Neu haben wir für Sie eingetragen:". */
private val NEW_LABEL =
    foldedRegex(
        """(?<![\p{L}])(?:(?:new|neuer?|neues|nouveau|nouvel(?:le)?|nuov[oa]) (?:appointment|date|time|termin|""" +
            """datum|slot|zeit|créneau|rendez-vous|horaire|appuntamento|data|orario|""" +
            """visit|start|beginn|besuch|visite|visita|début|inizio)(?: is| ist|$OF_YOURS)?|""" +
            """neu haben wir (?:(?:für )?(?:sie|dich|euch) )?(?:eingetragen|vorgemerkt|reserviert|""" +
            """notiert)) ?: ?(?:\p{L}{2,12},? )?$|""" +
            // A table's row has no colon.
            """^(?:new (?:visit|date|appointment)|neuer (?:termin|beginn)|nouvelle (?:date|visite)|""" +
            """nuova (?:data|visita)) (?:\p{L}{2,12},? )?$""",
    )

/** "I'll come on Thursday instead". */
private val COMING_ON =
    foldedRegex(
        """(?<![\p{L}])(?:i'll come|i will come|we'll come|we will come|ich komme|wir kommen|je passerai|""" +
            """je viendrai|nous passerons|vengo|veniamo|passo|passiamo|(?:we'll|we will) now see you|""" +
            """sehen wir uns (?:neu|nun)|nous vous (?:recevrons|attendons) (?:finalement|désormais)|""" +
            """(?:la|ti|vi) aspettiamo (?:ora|invece))(?: \p{L}{2,10}){0,2}?,? """ +
            """(?:\p{L}{2,12},? )?$""",
    )
private val SECOND_THOUGHT = Regex(""" (?:and|und|et) """)
private val INSTEAD =
    foldedRegex(
        """(?<![\p{L}])(?:instead|stattdessen|à la place|plutôt|invece|now see|uns neu|uns nun|""" +
            """finalement|désormais|ora)(?![\p{L}])""",
    )

/**
 * "Your lesson now takes place on": where it went, without a word for moving. So does "It is now on"
 * after the day it was.
 */
private val NOW_ON =
    Regex(
        """(?<![\p{L}])(?:(?:(?:now|will now) (?:takes? place|be held)|takes? place instead|""" +
            """findet (?:nun|neu|jetzt|stattdessen)|aura (?:desormais|finalement) lieu|""" +
            """si terra (?:invece|ora))(?: \p{L}{2,8})? (?:on|am|le|il)|""" +
            """(?:(?:it|and) is|it's) now(?: (?:booked|scheduled))? (?:on|for)|""" +
            """(?:is|are) now (?:booked|scheduled) (?:on|for)|""" +
            """(?:und|er|sie|es) ist (?:nun|jetzt|neu) am|(?:et|il) est (?:desormais|maintenant) le|""" +
            """(?:e ora|ora e|ed e ora) il),? (?:\p{L}{2,12},? )?$""",
    )

/** "New date:" under "Delivery postponed" is the parcel's, unless the words name a visit. */
internal fun movesNoVisit(about: String): Boolean =
    NO_VISIT.containsMatchIn(about) && !VISIT_NOUN.containsMatchIn(about)

/** A deadline, a payment or a parcel that moves is no visit. */
internal val NO_VISIT =
    wholeWords(
        listOf("deadline", "due date", "payment", "invoice", "delivery", "parcel", "package", "shipment") +
            listOf("\\p{L}{0,14}frist", "\\p{L}{0,14}zahlung(?:s\\p{L}{0,8})?", "\\p{L}{0,14}lieferung", "paket") +
            listOf("\\p{L}{0,8}liefertermin", "échéance", "délai", "livraison", "colis", "paiement", "scadenza") +
            listOf("consegna", "pacco", "pagamento"),
    )
private val ON_THE = Regex("""(?<![\p{L}])auf(?: den)?,? (?:\p{L}{2,12},? )?$""")
private val MOVED_AFTER = Regex("""(?: um [\d:. ]{1,8}(?:uhr)?)? (?:verschoben|verlegt)(?![\p{L}])""")
private val MOVING_AFTER = Regex("""(?: um [\d:. ]{1,8}(?:uhr)?)? (?:verschieben|verlegen)(?![\p{L}])""")
private val WE_MUST = foldedRegex("""(?<![\p{L}])(?:wir müssen|müssen wir|ich muss|muss ich)(?![\p{L}])""")

/** A change that may happen, or did not, or is only offered. */
private val UNSETTLED =
    foldedRegex(
        """[?]|n't|(?<![\p{L}])(?:can|could|$MAY_VERB|might|if|not|cannot|falls|wenn|kann|können|nicht|si|""" +
            """se|pas|non|puo|peut|pouvez|vielleicht|perhaps|maybe|forse|könnte[nt]?|pourrait|pourrions|potrebbe|""" +
            """potremmo)(?![\p{L}])""",
    )
private val VISIT =
    foldedRegex(
        """(?<![\p{L}])(?:appointment|booking|reservation|visit|consultation|interview|lesson|class|session|""" +
            """table|flight|$TERMIN|besuch|kurs|rendez-vous|seance|cours|vol|appuntamento|prenotazione|""" +
            """visita|lezione|volo|concert|show|performance|konzert|vorstellung|führung|concerto|spettacolo|""" +
            """spectacle|incontro|visite|event|veranstaltung)(?![\p{L}])""",
    )
