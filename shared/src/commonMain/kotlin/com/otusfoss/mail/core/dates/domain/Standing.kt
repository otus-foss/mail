package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * A call-off can leave the reader's visit where it is: it is a rule for a holiday or for bad weather,
 * or another sentence says that the reader's own stands. Both the mail that states a visit and a later
 * mail that takes it back ask here.
 */

/**
 * Those of the [calling] sentences that still speak of the reader's visit, in a mail of [mail]'s
 * sentences. Where one says that the reader's own stands, a call-off counts only when it names a day
 * or the reader's own visit.
 */
internal fun calledOffForTheReader(
    calling: List<Said>,
    mail: List<Said>,
): List<Said> {
    val left = calling.filterNot { isARule(it.words) }
    if (mail.none { saysTheReadersStands(it.words) }) return left
    return left.filter { it.days.isNotEmpty() || THE_READERS_OWN.containsMatchIn(it.words) }
}

/** Whether the mail says that the reader was put on another train or flight. */
internal fun saysRebooked(mail: List<Said>): Boolean = mail.any { REBOOKED.containsMatchIn(it.words) }

/** "There is no class in the holidays", "we would only cancel in a storm". */
internal fun isARule(sentence: String): Boolean =
    (IN_A_PERIOD.containsMatchIn(sentence) && !THE_READERS_OWN.containsMatchIn(sentence)) ||
        (WOULD.containsMatchIn(sentence) && ONLY_THEN.containsMatchIn(sentence))

private fun saysTheReadersStands(sentence: String): Boolean =
    STANDS.containsMatchIn(sentence) &&
        OF_THE_READER.containsMatchIn(sentence) &&
        !A_NEW_ONE.containsMatchIn(sentence) &&
        !NO_LONGER.containsMatchIn(sentence) &&
        // "Your cancellation is confirmed" confirms the call-off.
        !OF_A_CALL_OFF.containsMatchIn(sentence) &&
        !sentence.isSupposed()

/** A holiday named as a time, not as a reason: "wegen der Ferien" cancels this very lesson. */
private val IN_A_PERIOD =
    foldedRegex(
        """(?<![\p{L}])(?:during|over|in|on|an|während|pendant|durant|durante|nei|nelle)""" +
            """(?: the| der| den| les| le| la| l')?(?: ?\p{L}{1,14})?? ?""" +
            """(?:holidays|half.term|break|\p{L}{0,12}ferien|feiertagen?|vacances|jours fériés|vacanze|festivi)""" +
            """(?![\p{L}])""",
    )

private val WOULD =
    foldedRegex(
        """(?<![\p{L}])(?:would|würden?|müssten?|annulerions|annulerait|reporterions|dovremmo|annulleremmo|""" +
            """rinvieremmo)(?![\p{L}])""",
    )

private val ONLY_THEN =
    foldedRegex(
        """(?<![\p{L}])(?:only|nur|bei|seule?|seulement|qu'en|solo|soltanto|in case|en cas|in caso)(?![\p{L}])""",
    )

private val STANDS =
    foldedRegex(
        """(?<![\p{L}])(?:goes ahead|still (?:on|confirmed|stands)|stands|stays|""" +
            """(?:is|remains) (?:still )?(?:unaffected|unchanged|safe|the same)|remains (?:confirmed|booked)|""" +
            // A plain "is confirmed" may head a mail that goes on to cancel; "yours is" tells it apart.
            """(?<=(?<![\\p{L}])(?:yours|la vôtre|la (?:sua|tua)(?=,| è))[^.!?]{0,60}?)""" +
            """(?:is confirmed|confirmée?|confermat[oa]|bestätigt)|""" +
            """(?:not|isn't) affected|(?:does not|doesn't) affect|nothing changes|unaffected|takes place|""" +
            """findet(?: \p{L}{1,12}){0,3}? statt|bleibt|besteht|ändert sich nichts|betrifft[^.!?]{0,30}? nicht|""" +
            """nicht betroffen|verkehrt (?:planmäßig|wie)|gilt weiterhin|wie (?:vereinbart|geplant|gewohnt)|""" +
            """maintenue?|a(?: bien)? lieu|reste (?:confirmée?|fixée?|prévue?|maintenue?|inchangée?)|""" +
            """rien ne change|n'est pas concernée?|ne vous concerne pas|vous attend|(?:resta|rimane) confermat[oa]|""" +
            """resta|rimane|""" +
            """si fa|non cambia|non (?:la|ti|vi) riguarda|parte regolarmente|è valida|""" +
            """as (?:planned|arranged|agreed|booked|usual))(?![\p{L}])""",
    )

private val OF_THE_READER =
    foldedRegex(
        """(?<![\p{L}])(?:yours?|you|itself|ihr(?:e[mnrs]?)?|ihnen|sie|dein(?:e[mnrs]?)?|dich|dir|euch|""" +
            """votre|vos|vôtre|vous|ton|ta|tes|tu[oa]|su[oa]|vostr[oa]|la|""" +
            """the(?: \p{L}{1,12})? one|wir sehen uns|celle|celui|quell[oa]|""" +
            """(?:the|die|das) (?:concert|show|performance|konzert|vorstellung))(?![\p{L}])""",
    )

/** The reader's visit as a thing of theirs, which a call-off may name itself: not "your daughter". */
private val THE_READERS_OWN =
    foldedRegex(
        """(?<![\p{L}])(?:your|ihre[mnrs]?|ihr|dein(?:e[mnrs]?)?|euer|eure[mnrs]?|votre|vos|ton|tes|""" +
            """(?:il|la) (?:su[oa]|tu[oa]|vostr[oa])) (?:[\p{L}'-]{1,14} ){0,2}?$CALLED_OFF_THING""",
    )

private val OF_A_CALL_OFF = foldedRegex("""cancel|absage|abgesagt|storn|annul|disd""")

private val A_NEW_ONE =
    foldedRegex("""(?<![\p{L}])(?:new|neue[mnrs]?|neu|nouveau|nouvel(?:le)?|nuov[oa]|instead|stattdessen)(?![\p{L}])""")

private val NO_LONGER = foldedRegex("""(?<![\p{L}])(?:no longer|nicht mehr|ne plus|non più)(?![\p{L}])""")

private val REBOOKED =
    foldedRegex(
        """(?<![\p{L}])(?:re-?booked|umgebucht|reprotégée?|riprotett[oaie]|riprenotat[oaie]|""" +
            """(?:ti|vi|la) abbiamo spostat[oaie] sul?)(?![\p{L}])""",
    )
