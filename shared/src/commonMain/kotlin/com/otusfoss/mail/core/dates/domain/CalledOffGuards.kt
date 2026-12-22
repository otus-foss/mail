package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether [sentence], folded, says that this visit or booking was called off. It takes two things:
 * words for what happened, and no sign that the sender means anyone's. The finder, the booking data
 * and the conversation all ask here.
 */
internal fun saysCalledOff(sentence: String): Boolean {
    if (!mayCallOff(sentence)) return false
    val words = if (VISIT_WORDS.containsMatchIn(sentence)) sentence else PLACE_MOVED.replace(sentence, " ")
    // "There is no class" reads like a house rule's "no", and is none. The sender's own jazz night
    // and anyone's booking are not the reader's visit.
    return if (NO_CLASS.containsMatchIn(words)) {
        !isHypothetical(words)
    } else {
        happened(words) &&
            !DENIED.containsMatchIn(words) &&
            !isHouseRule(words) &&
            !OWN_NEWS.containsMatchIn(words) &&
            !saysOfAny(words)
    }
}

/** Whether [text], folded, holds any of the words this is about, which most sentences and mails do not. */
internal fun mayCallOff(text: String): Boolean = STEMS.any { it in text }

/** Whether [sentence] says that something does not take place, without a word for cancelled. */
internal fun saysDoesNotHappen(sentence: String): Boolean =
    NOT_HAPPENING.containsMatchIn(sentence) ||
        (VISIT_WORDS.containsMatchIn(sentence) && DROPS_OUT.containsMatchIn(sentence))

private fun happened(sentence: String): Boolean =
    CALLED_OFF.containsMatchIn(sentence) ||
        OFF_ALONE.matches(sentence) ||
        (MUST.containsMatchIn(sentence) && SORRY.containsMatchIn(sentence)) ||
        // "Your e-mail address is not confirmed" is about no booking.
        (NEEDS_A_BOOKING.any { it.containsMatchIn(sentence) } && namesABooking(sentence)) ||
        (saysDoesNotHappen(sentence) && pointsAtOne(sentence))

/** "It will not go ahead" needs something to be: a thing that is booked, the reader's, or a day. */
private fun pointsAtOne(sentence: String): Boolean =
    namesABooking(sentence) ||
        THE_READERS.containsMatchIn(sentence) ||
        SORRY.containsMatchIn(sentence) ||
        writtenDates(sentence, sentence).isNotEmpty()

/**
 * What a sender says will happen to anyone's appointment or plan says nothing about this one. A
 * sentence that opens by saying this one was cancelled is no rule, whatever follows.
 */
internal fun isHouseRule(sentence: String): Boolean =
    IN_CASE.containsMatchIn(sentence) ||
        (
            !saysThisWasCancelled(sentence) &&
                (HOW_TO_CANCEL.containsMatchIn(sentence) || HOUSE_RULE.containsMatchIn(sentence))
        )

private fun saysThisWasCancelled(sentence: String): Boolean {
    val opening = THIS_WAS_CANCELLED.find(sentence) ?: return false
    return !WHENEVER.containsMatchIn(opening.value)
}

/** Whether [sentence] only supposes what it says: "if", "when", "once you". */
internal fun isHypothetical(sentence: String): Boolean =
    IN_CASE.containsMatchIn(sentence) || WHENEVER.containsMatchIn(sentence)

/** "Unpaid reservations are cancelled" and "a table is cancelled" are about any, not about this one. */
private fun saysOfAny(sentence: String): Boolean =
    !HAPPENED.containsMatchIn(sentence) &&
        (ANY_ONE.containsMatchIn(sentence) || ANY_OF_THEM.containsMatchIn(sentence))

/** Whether the folded subject [title] says so. A policy or an insurance in it says nothing. */
internal fun callsOff(title: String): Boolean {
    val news = PLACE_MOVED.replace(ABOUT_CANCELLING.replace(title, " "), " ")
    return (OFF_WORDS.containsMatchIn(news) || saysDoesNotHappen(news)) && !isHypothetical(news)
}

/** Parts of every word below, so a text without one of them is not read sentence by sentence. */
private val STEMS =
    listOf("cancel", "called off", "move", "moving", "schedul", "postpon", "absag", "abgesagt", "storn") +
        listOf("verschob", "verschieb", "gestrichen", "annul", "disdett", "rinvi", "spostat", "report", "deplac") +
        listOf("supprim", "soppress", "statt", " aus", "ahead", "place", "lieu", "luogo", "terr", "entfall") +
        listOf("confirm", "bestatig", "bestaetig", "confermat", "honou", "honor", "host", "seat", "accommodate") +
        listOf("another", "new ", "nuova", "autre", "nouvelle", "anderen", "neuen", "salta", "someone else") +
        listOf("there ", "there's", "kein", "pas de", "non c")

/** The dot in "27. Januar" ends no sentence. */
private const val DROPPED =
    """(?:[^.!?]|(?<=\d)\.){0,60}?(?<![\p{L}])""" +
        """(?:abgesagt|absagen|storniert|stornieren|verschoben|verschieben|gestrichen)(?![\p{L}])"""

private val OFF_WORDS =
    wholeWords(
        listOf("cancell?ed", "cancellation", "moved", "rescheduled", "postponed", "abgesagt", "absage") +
            listOf("storniert", "stornierung", "verschoben", "annulée?", "annulation", "reportée?") +
            listOf("annullat[oa]", "annullamento", "cancellazione", "rinviat[oa]", "spostat[oa]") +
            listOf("\\p{L}{0,12}verschiebung", "\\p{L}{0,12}absage", "\\p{L}{0,12}stornierung") +
            listOf("storn(?:ierungs|o)bestätigung", "called off", "gestrichen", "supprimée?", "soppress[oa]"),
    )

/** A subject that is about how cancelling works, not about a cancellation. */
private val ABOUT_CANCELLING =
    Regex(
        """(?<![\p{L}])(?:free cancellation|""" +
            """cancellation (?:policy|terms|conditions|fees?|insurance|cover|protection|rights?)|""" +
            """(?:conditions|politique|frais|assurance) (?:d'|de l')annulation|""" +
            """(?:condizioni|politica|assicurazione|spese)(?: di)? (?:cancellazione|annullamento))(?![\p{L}])""",
    )

private val OFF_ALONE =
    Regex(
        """(?:cancell?ed|rescheduled|postponed|abgesagt|storniert|verschoben|gestrichen|annulee?|""" +
            """annullat[oa]|disdett[oa]|supprimee?|soppress[oa])[.!]?""",
    )

/** An adverb, as in "a bien été annulée" or "è stata regolarmente annullata". */
private const val WORD = """\p{L}{1,20}"""
private const val ITALIAN = """(?:è|è(?: $WORD)? stat[oa](?: $WORD)?)"""

private const val DONE = "(?:cancell?ed|moved|rescheduled|postponed|called off)"

private val CALLED_OFF =
    Regex(
        wholeWords(
            listOf("(?:was|were|is|are|got)(?: \\p{L}{1,14})? $DONE") +
                listOf("(?:has|have)(?: \\p{L}{1,14})? been $DONE") +
                listOf("(?:had|have) to (?:cancel|move|reschedule|postpone)", "müssen(?: wir)? leider absagen") +
                listOf("we(?: have|'ve)? (?:cancell?ed|moved|rescheduled|postponed) your") +
                listOf("we(?: have|'ve)? cancell?ed (?:the|this)") +
                listOf(
                    "unable to honou?r (?:this|your|the)",
                    "(?:given|gave) (?:your|the) (?:slot|place) to someone else",
                ) +
                listOf("(?:can ?not|can't|won't be able to|are unable to) (?:host|seat|accommodate) you") +
                listOf("we(?:'ll| will)? (?:need|have) to (?:find|arrange|agree) (?:a new|another) (?:date|day|time)") +
                listOf(
                    "mussen(?: wir)?(?: leider)? einen (?:neuen|anderen) (?:termin|tag) (?:finden|vereinbaren|suchen)",
                ) +
                listOf("nous devons (?:convenir d'|trouver |fixer )(?:une )?(?:autre|nouvelle) date") +
                listOf("dobbiamo (?:fissare|trovare|concordare) (?:un'altra|una nuova) data") +
                listOf("received your cancellation", "ihre absage erhalten", "bien reçu votre annulation") +
                listOf("ricevuto la tua disdetta", "ricevuto la sua disdetta") +
                listOf("a(?: $WORD)? été(?: $WORD)? (?:annulée?|reportée?|déplacée?|supprimée?)") +
                listOf("est(?: bien)? (?:annulée?|reportée?|supprimée?)") +
                listOf("(?:sont|ont(?: $WORD)? été(?: $WORD)?) (?:annulée?s|reportée?s|supprimée?s)") +
                listOf("$ITALIAN (?:annullat[oa]|rinviat[oa]|spostat[oa]|disdett[oa]|cancellat[oa]|soppress[oa])") +
                listOf("(?:sono|sono(?: $WORD)? stat[ie](?: $WORD)?) (?:annullat[ie]|soppress[ie])"),
        ).pattern + """|(?<![\p{L}])(?:wurde|wurden|ist|sind|wird)(?![\p{L}])$DROPPED""",
    )

/** A word, or a day with its ordinal dot. */
private const val TOKEN = """(?:\d{1,2}\.|[^ .!?]{1,20})"""

/** What does not take place, in the four languages. A delay is none of these: the day stands. */
private val NOT_HAPPENING =
    Regex(
        """(?<![\p{L}])(?:""" +
            """(?:can ?not|can't|can no longer|could not|couldn't|will not|won't|will no longer|is not|isn't|""" +
            """are not|aren't)(?: now| be)? (?:go(?:ing)? ahead|take place|taking place)|""" +
            """(?:kann|konnen|koennen|wird|werden)(?: $TOKEN){0,6}? nicht(?: mehr)? stattfinden|""" +
            """(?:findet|finden)(?: $TOKEN){0,6}? nicht(?: mehr)? statt|""" +
            """(?:fae?llt|fallen)(?: $TOKEN){0,4}? aus|""" +
            """ne (?:pourra|pourront|peut|peuvent) (?:pas|plus) avoir lieu|""" +
            """n'au(?:ra|ront|rait) (?:pas|plus) lieu|""" +
            """non (?:potra(?:nno)? (?:avere|aver) (?:piu )?luogo|avra(?:nno)? (?:piu )?luogo|""" +
            """si terra(?:nno)?)|e saltat[oa])(?![\p{L}])""",
    )

private val YOU_CANCELLED =
    Regex(
        wholeWords(
            listOf("you(?: have|'ve)? cancell?ed (?:your|the|this)", "vous avez annulé", "tu as annulé") +
                listOf("(?:hai|ha|avete) (?:annullato|disdetto)"),
        ).pattern + """|(?<![\p{L}])(?:du hast|sie haben)(?![\p{L}])$DROPPED""",
    )

private val NEEDS_A_BOOKING by lazy { listOf(UNCONFIRMED, YOU_CANCELLED) }

private val NO_CLASS =
    wholeWords(
        listOf("there (?:is|will be) no (?:class|lesson|course|session|training)(?! fee| charge)") +
            listOf("there's no (?:class|lesson|course|session|training)(?! fee| charge)") +
            listOf("(?:es gibt|findet) (?:[^ .]{1,20} ){0,2}kein(?:en)? (?:kurs|training|unterricht)") +
            listOf("il n'y (?:a|aura) pas de cours", "non (?:c'è|ci sarà) (?:lezione|corso)"),
    )

private val OWN_NEWS =
    Regex(
        """(?<![\p{L}])(?:our|unser(?:e[mnrs]?)?|notre|(?:la )?nostra|il nostro) (?:[\p{L}-]{1,20} )?""" +
            """\p{L}{0,20}(?:night|evening|quiz|party|market|brunch|open day|tasting|abend|fest|markt|soiree|""" +
            """marche|serata|festa)(?![\p{L}])""",
    )

/** "Your appointment has not been moved" says that everything stays. */
internal val DENIED =
    Regex(
        """(?:(?<![\p{L}])(?:not|never|nicht|nie|pas|jamais|non)|n't)(?: [\p{L}']{1,14}){0,2} """ +
            """(?:cancel|called off|moved|rescheduled|postponed|changed|abgesagt|stornier|verschob|verlegt|""" +
            """gestrichen|annul|disdett|supprim|soppress|deplace|reporte|spostat|rinviat)""",
    )

/** "entfällt" also speaks of a fee, so it counts only beside a word for the visit. */
private val DROPS_OUT = Regex("""(?<![\p{L}])(?:entfae?llt|entfallen)(?![\p{L}])""")

private val HOW_TO_CANCEL =
    wholeWords(
        listOf("can cancel", "may cancel", "to cancel", "cancel any ?time", "cancel before", "cancel at any time") +
            listOf("can be (?:moved|cancell?ed|rescheduled)", "kündigen", "stornieren können", "pouvez résilier") +
            listOf("pouvez annuler", "puoi disdire", "può disdire", "puoi annullare"),
    )

/** "Your appointment on Friday was cancelled", "we have cancelled your booking". */
private val THIS_WAS_CANCELLED =
    Regex(
        """^(?:(?:unfortunately|sorry|leider|malheureusement|purtroppo),? )?""" +
            """(?:(?:your|ihre?|dein[e]?|votre|il (?:tuo|suo)) [^,]{0,60}?""" +
            """(?<![\p{L}])(?:has been|have been|was|wurde|a (?:bien )?ete|è stat[oa]|e stat[oa]) [^,]{0,30}?""" +
            """(?<![\p{L}])(?:cancell?ed|abgesagt|storniert|gestrichen|annulee?|supprimee?|annullat[oa]|""" +
            """soppress[oa]|disdett[oa])|""" +
            """(?:[^,]{0,60}, )?we(?: have|'ve)? cancell?ed your)""",
    )

/** Words that make a sentence about every time something happens, not about one that did. */
private const val EVERY_TIME =
    """when|where|whenever|wherever|once|as soon as|every|each|wann immer|sobald|jede[rsmn]?|alle(?! \d| ore)|""" +
        """(?:that|which) (?:is|are|gets|was|were) cancell?ed|lorsqu\p{L}{0,3}|quand|des qu\p{L}{0,3}|""" +
        """toute?s?|chaque|quando|ogni|qualsiasi"""

private val WHENEVER = Regex("""(?<![\p{L}])(?:$EVERY_TIME)(?![\p{L}])""")

/** A rule for every visit: how long before, what happens after. A German one may open with its verb. */
private val HOUSE_RULE =
    Regex(
        wholeWords(
            listOf("24 stunden", "hours?", "stunden", "vorher", "im voraus", "notice", "any", "after") +
                listOf("less than", "si le", "si la", "si l'\\p{L}{0,20}", "se l'\\p{L}{0,20}"),
        ).pattern +
            // "all'" is Italian for "at the", and "no. 418" is a number.
            """|(?<![\p{L}])(?:$EVERY_TIME|all(?!')|no(?!['.]| longer| need| matter| ?[a-z]{0,3}\d))(?![\p{L}])""" +
            """|^(?:mussen|konnen|wird|werden|mochten|sollten|sollte|muss|kann|konnt|kommen|sind|ist|haben|hat) """,
    )

/** "muss abgesagt werden" is a rule of the house; with "leider" it is about this visit. */
private val MUST = Regex("""(?<![\p{L}])(?:muss|musste|mussen|mussten)(?![\p{L}])$DROPPED""")

private val SORRY = wholeWords(listOf("leider", "unfortunately", "sorry", "malheureusement", "purtroppo"))

private val THE_READERS =
    wholeWords(
        listOf("your", "ihr(?:e[mnrs]?)?", "dein(?:e[mnrs]?)?", "euer", "eure[mnrs]?", "votre", "vos", "ton", "ta") +
            listOf("tes", "il tuo", "il suo", "la tua", "la sua", "i tuoi", "i suoi"),
    )

/** Words for what did happen, so that a sentence with one is about something real. */
private val HAPPENED =
    wholeWords(
        listOf("was", "were", "has", "have", "had", "got", "wurde", "wurden", "hat", "haben") +
            listOf("(?:a|ont)(?: $WORD)? été") +
            listOf("avons", "abbiamo", "stat[oaie]"),
    )

/** "A booking is cancelled", "eine Buchung wird storniert". */
private val ANY_ONE =
    Regex(
        """(?<![\p{L}])(?:a|an|ein|eine|einen|un|une|uno|una) (?:[\p{L}-]{1,20} )?""" +
            """(?:booking|reservation|appointment|ticket|order|table|event|show|class|session|termin|buchung|""" +
            """reservierung|bestellung|rendez-vous|commande|prenotazione|appuntamento|ordine)(?![\p{L}])""",
    )

/** "Unpaid bookings are cancelled": a plural that opens the sentence with no "your" before it. */
private val ANY_OF_THEM =
    Regex(
        """^(?:(?!your |the |our |these |ihre |die |deine |vos |les |nos )\p{L}{1,20} )?""" +
            """(?:bookings|reservations|appointments|tickets|orders|shows|events|classes|termine|buchungen|""" +
            """reservierungen|bestellungen|commandes|prenotazioni|appuntamenti)(?![\p{L}])""",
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
