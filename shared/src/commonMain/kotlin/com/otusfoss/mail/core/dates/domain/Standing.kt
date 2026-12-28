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
    if (calling.isEmpty()) return calling
    val left = calling.filterNot { isARule(it.words) }
    return when {
        saysTheReadersStands(mail) -> {
            left.filter { it.days.isNotEmpty() || isOfTheReaders(it.words) }
        }

        // Beside "the rest stays", what names another thing and no day is all that is off: a sunshade.
        mail.any { saysTheRestStands(it.words) } -> {
            left.filterNot { it.days.isEmpty() && !isOfTheReaders(it.words) && namesAnotherThing(it.words) }
        }

        else -> {
            left
        }
    }
}

private fun isOfTheReaders(sentence: String): Boolean = THE_READERS_OWN.containsMatchIn(sentence)

internal fun saysTheRestStands(sentence: String): Boolean =
    THE_REST_STANDS.containsMatchIn(sentence) && !NO_LONGER.containsMatchIn(sentence) && !NOT.containsMatchIn(sentence)

/** Whether a sentence of [mail] says that the reader's own visit stands. */
internal fun saysTheReadersStands(mail: List<Said>): Boolean = mail.any { saysTheReadersStands(it.words) }

/** Whether the mail says that the reader was put on another train or flight. */
internal fun saysRebooked(mail: List<Said>): Boolean = mail.any { it.words.affirms(REBOOKED) }

/** "There is no class in the holidays", "we would only cancel in a storm". */
internal fun isARule(sentence: String): Boolean =
    (IN_A_PERIOD.containsMatchIn(sentence) && !THE_READERS_OWN.containsMatchIn(sentence)) ||
        (WOULD.containsMatchIn(sentence) && ONLY_THEN.containsMatchIn(sentence)) ||
        IN_THAT_WEATHER.containsMatchIn(sentence)

private fun saysTheReadersStands(sentence: String): Boolean =
    SEE_YOU.containsMatchIn(sentence) || AS_IT_IS.containsMatchIn(sentence) || standsForTheReader(sentence)

private fun standsForTheReader(sentence: String): Boolean =
    STANDS.containsMatchIn(sentence) &&
        OF_THE_READER.containsMatchIn(sentence) &&
        !A_NEW_ONE.containsMatchIn(sentence) &&
        !NO_LONGER.containsMatchIn(sentence) &&
        !MONEY_KEPT.containsMatchIn(sentence) &&
        // "Your cancellation is confirmed" confirms the call-off. "Mardi est annulé, jeudi est maintenu" does not.
        STANDS.findAll(sentence).any { !OF_A_CALL_OFF.containsMatchIn(sentence.around(it.range)) } &&
        !sentence.isSupposed()

/** A holiday named as a time, not as a reason: "wegen der Ferien" cancels this very lesson. */
private val IN_A_PERIOD =
    foldedRegex(
        """(?<![\p{L}])(?:during|over|in|on|an|während|pendant|durant|durante|nei|nelle)""" +
            """(?: the| der| den| les| le| la| l')?(?: ?\p{L}{1,14})?? ?""" +
            """(?:holidays|half.term|break|\p{L}{0,12}ferien|feiertagen?|vacances|jours fériés|vacanze|festivi)""" +
            """(?![\p{L}])""",
    )

/** "Bei Sturm müssen wir absagen" is of any storm, and "wegen des Sturms" of this one. */
private val IN_THAT_WEATHER =
    foldedRegex(
        """(?<![\p{L}])(?:bei (?:schlechtem wetter|sturm|gewitter|regen|schnee|unwetter|glatteis|nebel)|""" +
            """in (?:bad|poor|severe) weather|par mauvais temps)(?![\p{L}])""",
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
        """(?<![\p{L}])(?<!non )(?<!no longer )(?:goes ahead|still (?:on|confirmed|stands)|stands|stays|""" +
            """(?:is|remains) (?:still )?(?:unaffected|unchanged|safe|the same)|remains (?:confirmed|booked)|""" +
            // A plain "is confirmed" may head a mail that goes on to cancel; "yours is" tells it apart.
            """(?<=(?<![\p{L}])(?:yours|la vôtre|la (?:sua|tua)(?=,| è))[^.!?]{0,60}?)""" +
            """(?:is confirmed|confirmée?|confermat[oa]|bestätigt)|""" +
            """(?:not|isn't) affected|(?:does not|doesn't) affect|nothing changes|unaffected|takes place|""" +
            """findet(?: (?!(?:nicht|kein)\p{L}{0,2} )\p{L}{1,12}){0,3}? statt|bleibt|besteht|ändert sich nichts|""" +
            """betrifft[^.!?]{0,30}? nicht|""" +
            """nicht betroffen|verkehrt (?:planmäßig|wie)|gilt weiterhin|wie (?:vereinbart|geplant|gewohnt)|""" +
            """maintenue?|a(?: bien)? lieu|reste (?:confirmée?|fixée?|prévue?|maintenue?|inchangée?)|""" +
            """rien ne change|n'est pas concernée?|ne vous concerne pas|vous attend|(?:resta|rimane) confermat[oa]|""" +
            """resta|rimane|""" +
            """si fa|ci siamo|non cambia|non (?:la|ti|vi) riguarda|parte regolarmente|è valida|""" +
            """as (?:planned|arranged|agreed|booked|usual|normal))(?![\p{L}])""",
    )

/** "See you on the 28th", "Bis Donnerstag!", "À jeudi": the sender still counts on it. */
private val SEE_YOU =
    foldedRegex(
        """^ ?(?:see you (?:on|then|there|at|(?:next )?$NAMED_DAY)|""" +
            """bis (?:zum \d|(?:am |nächsten )?$NAMED_DAY)|(?:à|a) $NAMED_DAY(?=[ .!]|$))""",
    )

/** "The time is the same", "looking forward to it", "let's leave it as it is", "wir lassen es so". */
private val AS_IT_IS =
    foldedRegex(
        """(?<![\p{L}])(?:(?:leave|keep) (?:it|things|everything) as (?:it is|they are|planned)|""" +
            """lassen (?:wir )?(?:es|alles) (?:also |dann )?(?:so|dabei|wie)|(?:bleibt|bleiben) (?:es |""" +
            """alles )?(?:so|dabei|""" +
            """beim alten)|gard(?:e|ons|ez) (?:donc )?(?:l'heure|la date|le rendez-vous)|""" +
            """lasciamo (?:tutto )?(?:com'è|così)|""" +
            """(?:time|day|date) (?:is|stays|remains) (?:the same|unchanged)|""" +
            // The other day is the one that is off.
            """(?:but|aber|mais|ma) (?:on |am |le )?$NAMED_DAY (?:is|ist|est|è|va|geht|klappt|passt) (?:fine|ok|""" +
            """okay|""" +
            """on|good|gut|bien|bon|bene)|(?:but|aber|mais|ma) (?:am )?$NAMED_DAY (?:geht|klappt|passt)|""" +
            """(?:looking|look) forward to (?:it|seeing you(?: (?:then|there|both|all))?)(?= ?(?:[.!]|$))|""" +
            """an der (?:zeit|uhrzeit) ändert sich nichts|(?:uhrzeit|zeit|termin) bleibt|""" +
            """freue(?:n)? (?:mich|uns)(?: schon| sehr)?(?: (?:darauf|drauf|auf (?:sie|dich|euch)))?(?= ?(?:[.!]|""" +
            """$))|""" +
            """(?:l'heure|la date|l'horaire) (?:ne change pas|reste)|""" +
            """(?:l'orario|la data|l'ora) (?:resta|rimane|non cambia))(?![\p{L}])""",
    )

private val OF_THE_READER =
    foldedRegex(
        """(?<![\p{L}])(?:yours?|you|itself|ihr(?:e[mnrs]?)?|ihnen|sie|dein(?:e[mnrs]?)?|dich|dir|euch|""" +
            """votre|vos|vôtre|vous|ton|ta|tes|tu[oa]|su[oa]|vostr[oa]|la|""" +
            """the(?: \p{L}{1,12})? one|wir sehen uns|celle|celui|quell[oa]|""" +
            """(?:the|die|das) (?:concert|show|performance|konzert|vorstellung))(?![\p{L}])""",
    )

/** The reader's visit as a thing of theirs, which a call-off may name itself: not "your daughter". */
internal val THE_READERS_OWN =
    foldedRegex(
        """(?<![\p{L}])(?:your|ihre[mnrs]?|ihr|dein(?:e[mnrs]?)?|euer|eure[mnrs]?|votre|vos|ton|tes|""" +
            """(?:il|la) (?:su[oa]|tu[oa]|vostr[oa])) (?:[\p{L}'-]{1,14} ){0,2}?$CALLED_OFF_THING""",
    )

/** "Everything else stays as booked", "alle anderen Abende finden statt". */
private val THE_REST_STANDS =
    foldedRegex(
        """(?<![\p{L}])(?:(?:all (?:the |your )?other|the other|everything else|the rest|""" +
            """alle (?:anderen|übrigen)|alles (?:andere|übrige)|der rest|(?:tout )?le reste|les autres|""" +
            """(?:tutto )?il resto|(?:tutti )?gli altri|(?:tutte )?le altre)(?![\p{L}])""" +
            """(?: [\p{L}']{1,14}){0,4}? (?:stays?|remains?|goes? ahead|unchanged|as (?:planned|booked)|""" +
            """(?:finden|findet)(?: [\p{L}]{1,12}){0,3}? statt|bleib(?:t|en)|reste(?:nt)?|maintenue?s?|""" +
            """(?:a|ont) lieu|rimane|rimangono|resta(?:no)?)(?![\p{L}]))""",
    )

private val NOT = foldedRegex("""(?<![\p{L}])(?:not|nicht|pas|non)(?![\p{L}])|n't""")

private val OF_A_CALL_OFF = foldedRegex("""cancel|absage|abgesagt|storn|annul|disd""")

private val A_NEW_ONE =
    foldedRegex("""(?<![\p{L}])(?:new|neue[mnrs]?|neu|nouveau|nouvel(?:le)?|nuov[oa]|instead|stattdessen)(?![\p{L}])""")

private val NO_LONGER = foldedRegex("""(?<![\p{L}])(?:no longer|nicht mehr|ne plus|non più)(?![\p{L}])""")

/** "Your credit stays on your account". */
private val MONEY_KEPT =
    foldedRegex("""(?<![\p{L}])(?:credit|voucher|deposit|guthaben|gutschein|avoir|acompte|credito|buono)(?![\p{L}])""")

private val REBOOKED =
    foldedRegex(
        """(?<![\p{L}])(?:re-?booked|umgebucht|reprotégée?|riprotett[oaie]|riprenotat[oaie]|""" +
            """(?:ti|vi|la) abbiamo spostat[oaie] sul?)(?![\p{L}])""",
    )
