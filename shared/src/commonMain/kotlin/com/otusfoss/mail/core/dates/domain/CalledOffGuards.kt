package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/** The words for a visit or a booking that was called off, which the phrases and the booking data share. */

internal fun saysCalledOff(sentence: String): Boolean {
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
internal fun isHouseRule(sentence: String): Boolean =
    IN_CASE.containsMatchIn(sentence) ||
        (
            !THIS_WAS_CANCELLED.containsMatchIn(sentence) &&
                (HOW_TO_CANCEL.containsMatchIn(sentence) || HOUSE_RULE.containsMatchIn(sentence))
        )

/** "entfällt" also speaks of a fee, so it counts only beside a word for the visit. */
private fun doesNotHappen(sentence: String): Boolean =
    UNCONFIRMED.containsMatchIn(sentence) ||
        (VISIT.containsMatchIn(sentence) && NO_SHOW.containsMatchIn(sentence))

internal fun callsOff(title: String): Boolean =
    OFF_WORDS.containsMatchIn(PLACE_MOVED.replace(title.replace("free cancellation", ""), " "))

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
            listOf("annullat[oa]", "annullamento", "cancellazione", "rinviat[oa]", "spostat[oa]") +
            listOf("\\p{L}{0,12}verschiebung", "\\p{L}{0,12}absage", "\\p{L}{0,12}stornierung") +
            listOf("storn(?:ierungs|o)bestätigung"),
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
