package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * A sentence with a word for calling off that is no news: a condition with no "if", or the rule for
 * every visit of a kind. It takes nothing back, however it goes on.
 */

/** Whether the folded [sentence] is such a condition or rule. */
internal fun isNoNewsOfAVisit(sentence: String): Boolean =
    VERB_FIRST_CONDITION.containsMatchIn(sentence) || isForAnyOfThem(sentence)

/**
 * "Every missed lesson is charged", "Tout rendez-vous annulé est dû". "Every class on Thursday is off"
 * and "every lesson has been cancelled" are news.
 */
private fun isForAnyOfThem(sentence: String): Boolean =
    (ANY_ONE_OF_THEM.containsMatchIn(sentence) || SUCH_ONES_ARE_CHARGED.containsMatchIn(sentence)) &&
        !TOLD_AS_NEWS.containsMatchIn(sentence) &&
        !A_DAY.containsMatchIn(sentence.withDaysSpoken())

/**
 * A German sentence that opens with its verb and goes on after a comma with another is a condition:
 * "Fällt Ihr Zug aus, ist die Zugbindung aufgehoben". "Wird leider verschoben, wir melden uns" is not.
 */
internal val VERB_FIRST_CONDITION =
    foldedRegex(
        """^(?:(?:fällt|fallen|sollten?)(?![\p{L}])|""" +
            """(?:wird|werden|kann|können) (?=(?:der|die|das|den|dem|ein(?:e[mnrs]?)?|ihr(?:e[mnrs]?)?|sie|es|""" +
            """diese[rsmn]?|dein(?:e[mnrs]?)?|du)(?![\p{L}])))""" +
            """(?:[^.!?,]|(?<=\d)\.){0,80}, ?""" +
            """(?:ist|sind|so|dann|wird|werden|erhalten|bekommen|können|kann|gilt|haben|melden|entfällt|entfallen|""" +
            """berechnen|verrechnen|erlischt|entsteht|entstehen|fällt|fallen)(?![\p{L}])""",
    )

private const val RULE_FOLLOWS =
    """(?:please note(?: that)?|(?:as a )?reminder|(?:please )?remember(?: that)?|note(?: that)?|after that|""" +
        """hinweis|bitte beachten sie|zur erinnerung|wir erinnern daran|danach|nach ablauf dieser frist|""" +
        """(?:pour )?rappel|(?:nous vous rappelons|veuillez noter|merci de noter) que|passé ce délai|""" +
        """promemoria|attenzione|nota bene|(?:si ricorda|vi ricordiamo|le ricordiamo) che|""" +
        """(?:oltre|trascorso) (?:tale|questo) termine)"""

/**
 * One of a kind, whichever it is: not "each of your appointments" and not "toute la séance". A rule opens
 * with it or after a word that announces it, while "your lesson is off and we refund every lesson you
 * paid for" is news first.
 */
private val ANY_ONE_OF_THEM =
    foldedRegex(
        """^[^\p{L}]{0,4}(?:$RULE_FOLLOWS ?[:,]? )?""" +
            """(?:every|any|each|jede[rs]?|ogni|qualsiasi|qualunque|chaque|toute?) """ +
            """(?!(?:of|la|le|les|the|your|our|di|de|der|die|das|ihre|deine)(?![\p{L}])|l')""" +
            """(?:[\p{L}'-]{1,20} ){0,3}?$CALLED_OFF_THING""",
    )

/** "Missed or cancelled appointments are charged at £20": the fee for any of them, with no word for every one. */
private val SUCH_ONES_ARE_CHARGED =
    foldedRegex(
        """^[^\p{L}]{0,4}(?:$RULE_FOLLOWS ?[:,]? )?(?:(?:les|gli|le) )?""" +
            """(?:(?!(?:your|the|our|these|those|my|vos|votre|nos) )[\p{L}'-]{1,20} ){0,3}?""" +
            """(?:appointments|bookings|reservations|tables|sessions|classes|lessons|visits|rendez-vous|""" +
            """réservations|séances|appuntamenti|prenotazioni) (?:[\p{L}'-]{1,20} ){0,4}?""" +
            """(?:(?:are|will be) (?:\p{L}{1,12} )?(?:charged|billed|chargeable)|incur|""" +
            """(?:sont|seront) (?:\p{L}{1,12} )?(?:facturée?s?|dus?|dues?)|""" +
            """(?:sono|saranno|vengono|verranno) (?:\p{L}{1,12} )?(?:addebitat[ie]|fatturat[ie]))(?![\p{L}])""",
    )

private val TOLD_AS_NEWS =
    foldedRegex(
        """(?<![\p{L}])(?:(?:has|have)(?: (?!not )\p{L}{1,14})? been|we(?:'ve| have)|wurden?|(?:a|ont) été|""" +
            """(?:è|sono) stat[oaie]|avons|abbiamo|wir müssen|müssen wir|nous devons|dobbiamo|leider|""" +
            """unfortunately|sorry|malheureusement|purtroppo|you have with|this (?:week|month|morning|afternoon)|""" +
            """diese woche|cette semaine|questa settimana|until further notice|bis auf weiteres)""" +
            """(?![\p{L}])""",
    )

private val A_DAY = foldedRegex("""(?<![\p{L}])$NAMED_DAY(?![\p{L}])""")
