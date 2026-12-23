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
    // These words name the visit themselves, so no noun for one has to stand by them.
    val itself =
        NEW_LABEL.find(head)
            ?: MOVED_IT.find(head)
            ?: COMING_ON.find(head)?.takeIf { INSTEAD.containsMatchIn(sentence) }
    val found =
        itself
            ?: MOVED_TO.find(head)
            ?: NOW_ON.find(head)
            ?: ON_THE.find(head)?.takeIf { movedAfter(date) }
            ?: return null
    val about = "${context.subject} $sentence"
    // "I'll come on Thursday instead and work late if that's all right": the doubt is about the second.
    val doubt = if (itself == null) sentence else SECOND_THOUGHT.split(sentence, limit = 2).first()
    val settled =
        !UNSETTLED.containsMatchIn(doubt) &&
            (itself != null || VISIT_NOUN.containsMatchIn(about) || VISIT.containsMatchIn(about)) &&
            !NO_VISIT.containsMatchIn(about)
    val range = start + found.range.first until date.range.first
    return Cue(DateKind.Event, range, anew = true).takeIf { settled }
}

/** Whether [words] leave a move open: a question, a "might" or a "not". */
internal fun leavesTheMoveOpen(words: String): Boolean = UNSETTLED.containsMatchIn(words)

/** German puts the verb behind the day: "auf den 28. Januar verschoben". */
private fun DateLine.movedAfter(date: WrittenDate): Boolean {
    val after = timeAfter(date.range.last)?.end ?: (date.range.last + 1)
    return MOVED_AFTER.matchesAt(folded, after)
}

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
            """reportee?|deplacee?|avancee?|decalee?|spostat[oa]|rinviat[oa]|anticipat[oa]|posticipat[oa]|$MOVING)""" +
            """(?![\p{L}])[^!?;]{0,60}?(?<![\p{L}])(?:to|for|auf|au|al|a)(?: den| the)?,? (?:\p{L}{2,12},? )?$""",
    )

/** "Spostiamo a giovedì": nothing stands between the move and the day, so the mail's visit is meant. */
private val MOVED_IT =
    Regex(
        """(?<![\p{L}])(?:we(?:'re| are) (?:moving|rescheduling) it to|spostiamo a|rinviamo a|""" +
            """(?:wir verschieben|verschieben wir) auf)(?: den| the)?,? (?:\p{L}{2,12},? )?$""",
    )

/** "Your new appointment is:", "Neu haben wir für Sie eingetragen:". */
private val NEW_LABEL =
    foldedRegex(
        """(?<![\p{L}])(?:(?:new|neuer?|neues|nouveau|nouvel(?:le)?|nuov[oa]) (?:appointment|date|time|termin|""" +
            """datum|rendez-vous|horaire|appuntamento|data|orario)(?: is| ist)?|neu haben wir (?:(?:für )?""" +
            """(?:sie|dich|euch) )?(?:eingetragen|vorgemerkt|reserviert|notiert)) ?: ?(?:\p{L}{2,12},? )?$""",
    )

/** "I'll come on Thursday instead". */
private val COMING_ON =
    Regex(
        """(?<![\p{L}])(?:i'll come|i will come|we'll come|we will come|ich komme|wir kommen|je passerai|""" +
            """je viendrai|nous passerons|vengo|veniamo|passo|passiamo)(?: \p{L}{2,10}){0,2}?,? """ +
            """(?:\p{L}{2,12},? )?$""",
    )
private val SECOND_THOUGHT = Regex(""" (?:and|und|et) """)
private val INSTEAD = foldedRegex("""(?<![\p{L}])(?:instead|stattdessen|à la place|plutôt|invece)(?![\p{L}])""")

/** "Your lesson now takes place on": where it went, without a word for moving. */
private val NOW_ON =
    Regex(
        """(?<![\p{L}])(?:(?:now|will now) (?:takes? place|be held)|takes? place instead|""" +
            """findet (?:nun|neu|jetzt|stattdessen)|aura (?:desormais|finalement) lieu|""" +
            """si terra (?:invece|ora))(?: \p{L}{2,8})? (?:on|am|le|il),? (?:\p{L}{2,12},? )?$""",
    )

/** A deadline, a payment or a parcel that moves is no visit. */
private val NO_VISIT =
    wholeWords(
        listOf("deadline", "due date", "payment", "invoice", "delivery", "parcel", "package", "shipment") +
            listOf("\\p{L}{0,14}frist", "\\p{L}{0,14}zahlung(?:s\\p{L}{0,8})?", "\\p{L}{0,14}lieferung", "paket") +
            listOf("\\p{L}{0,8}liefertermin", "échéance", "délai", "livraison", "colis", "paiement", "scadenza") +
            listOf("consegna", "pacco", "pagamento"),
    )
private val ON_THE = Regex("""(?<![\p{L}])auf(?: den)?,? (?:\p{L}{2,12},? )?$""")
private val MOVED_AFTER = Regex("""(?: um [\d:. ]{1,8}(?:uhr)?)? (?:verschoben|verlegt)(?![\p{L}])""")

/** A change that may happen, or did not, or is only offered. */
private val UNSETTLED =
    foldedRegex(
        """[?]|n't|(?<![\p{L}])(?:can|could|may|might|if|not|cannot|falls|wenn|kann|können|nicht|si|se|pas|non|""" +
            """puo|peut|pouvez|vielleicht|perhaps|maybe|forse)(?![\p{L}])""",
    )
private val VISIT =
    foldedRegex(
        """(?<![\p{L}])(?:appointment|booking|reservation|visit|consultation|interview|lesson|class|session|""" +
            """table|flight|$TERMIN|besuch|kurs|rendez-vous|seance|cours|vol|appuntamento|prenotazione|""" +
            """visita|lezione|volo)(?![\p{L}])""",
    )
