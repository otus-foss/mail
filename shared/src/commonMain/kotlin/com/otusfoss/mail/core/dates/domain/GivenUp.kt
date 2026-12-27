package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * Ways of taking a visit back that name neither "cancelled" nor a day: a cancellation that was taken
 * note of, a booking that was removed, something that came up, a visit that needs a new date.
 */

/** Whether the folded [sentence], in a later mail, gives the visit up in one of these ways. */
internal fun saysItIsGivenUp(sentence: String): Boolean {
    // "Something has come up, can we find another time?" is news first and a question after.
    val news = if (sentence.endsWith('?')) sentence.substringBeforeLast(", ", "") else sentence
    return mayGiveUp(news) &&
        !NOT_THIS_ONE.containsMatchIn(news) &&
        !OF_A_LIST.containsMatchIn(news) &&
        (
            news.takesAway() ||
                SAID_OFF.any { it.containsMatchIn(news) } ||
                (A_CANCELLATION.containsMatchIn(news) && news.affirms(TAKEN_NOTE_OF))
        ) &&
        !news.isSupposed()
}

/** Whether [text], folded, may hold such a sentence, so that most mails are not read for it. */
internal fun mayGiveUp(text: String): Boolean = GIVEN_UP_STEMS.any { it in text }

/** "We have not removed you" and "nicht anderweitig vergeben" leave the place to the reader. */
private fun String.takesAway(): Boolean = TAKEN_AWAY.any { phrase -> phrase.findAll(this).any { !denies(it.range) } }

/** Whether a denial stands inside [phrase] or in the two words before it. */
private fun String.denies(phrase: IntRange): Boolean {
    val before = substring(0, phrase.first).trimEnd().split(' ').takeLast(DENIAL_WORDS)
    val near = (before + substring(phrase)).joinToString(" ")
    return near.negates(near.indices)
}

private const val DENIAL_WORDS = 2

private val A_CANCELLATION =
    foldedRegex(
        """(?<![\p{L}])(?:your|ihre|deine|eure|votre|ta|(?:la )?(?:sua|tua|vostra)) (?:cancellation|""" +
            """request to cancel|absage|""" +
            """stornierung|abmeldung|annulation|disdetta|cancellazione)(?![\p{L}])""" +
            """(?! (?:fee|policy|charge|cover|insurance|rights?))""",
    )

private val TAKEN_NOTE_OF =
    foldedRegex(
        """(?<![\p{L}])(?:received|processed|confirmed|noted|recorded|gone through|thanks|thank you|""" +
            """erhalten|eingegangen|vermerkt|notiert|bestätigt|verbucht|bearbeitet|danke?|""" +
            """en compte|enregistrée|confirmée|reçue|notée|merci|""" +
            """registrata|ricevut[oa]|confermata|annotata|grazie)(?![\p{L}])""",
    )

/** "We've removed you from our mailing list". */
private val OF_A_LIST =
    foldedRegex(
        """(?<![\p{L}])(?:mailing|newsletter|verteiler|e?-?mail-?liste|liste de diffusion|""" +
            """(?:off|from|de|dalla) (?:the |our |la |notre )?(?:waiting ?list|liste d'attente|lista d'attesa)|""" +
            """warteliste (?:genommen|gestrichen|entfernt))(?![\p{L}])""",
    )

private const val FEW_WORDS = """(?:\p{L}{1,12} ){0,3}?"""
private const val ANOTHER_TIME = """(?:(?:a |an )?(?:new|another|different) (?:date|day|time|slot|appointment))"""

private const val HELD_FOR_YOU =
    """(?:table|place|spot|seat|slot|booking|reservation|tisch|platz|tavolo|posto|prenotazione)"""

/** Removals, places given to others and changed plans, which a "not" turns round. */
private val TAKEN_AWAY =
    listOf(
        // Removed. "Taken" alone is also how a booking or its fee is accepted.
        """(?:i|we)(?:'ve| have)? $FEW_WORDS(?:(?:removed|deleted) (?:your $CALLED_OFF_THING|your name|""" +
            """you (?:off|from|out of))|taken (?:you (?:off|from|out of)|your name off|""" +
            """your $CALLED_OFF_THING (?:off|out of)))""",
        """(?:sie|dich|euch) (?:\p{L}{1,12} ){0,4}?(?:ausgetragen|herausgenommen|abgemeldet|ausgebucht)""",
        """(?:vous (?:ai|avons)|t'ai) (?:bien )?(?:retirée?|enlevée?|rayée?|désinscrite?)s?""",
        """(?:la |l'|ti |vi )(?:ho|abbiamo) (?:tolt|cancellat|rimoss|depennat)\p{L}""",
        """(?:freed(?: up)?|given away|let go of) (?:your|the) $CALLED_OFF_THING""",
        // A table or a place given back.
        """(?:let|given|handed) (?:your|the) (?:\p{L}{1,12} ){0,2}?$HELD_FOR_YOU (?:go|up|back)""",
        """(?:rendu|libéré|laissé) (?:votre|ta) (?:table|place|créneau)""",
        // "Disdetto" also ends a plan, so what is given up stands here by name.
        """(?:lasciato libero|liberato|disdetto) (?:il|la) (?:(?:suo|sua|tuo|tua|vostro|vostra) )?$HELD_FOR_YOU""",
        """(?:tavolo|posto) (?:[^.!?,]{0,30}? )?(?:l'ho|lo ho|l'abbiamo) (?:già )?(?:disdetto|annullato|cancellato)""",
        """aus (?:dem|unserem) (?:kalender|plan|terminplan) (?:genommen|gelöscht|gestrichen|entfernt)""",
        """(?:termin|platz|tisch) (?:wieder )?freigegeben|libéré (?:votre|(?:le|la) (?:table|place|créneau))""",
        """(?:i|we)(?:'ve| have)? taken it (?:out|off)""",
        """(?:your|ihren?|deinen?|votre|ta|(?:il|la) (?:suo|sua|tuo|tua)) (?:$CALLED_OFF_THING|spot|place|platz|""" +
            """posto) $FEW_WORDS(?:given|passed on|offered|reallocated|vergeben|attribuée?|donnée?|""" +
            """assegnat[oa]|dat[oa]|gone) (?:to |à |a |an )?$FEW_WORDS(?:else|someone|somebody|another|other|""" +
            """jemand|andere[nr]?|autre|""" +
            """altr[oa])""",
        """(?:gave|given|had to give|(?:ai|avons) (?:dû )?(?:donner|donné|attribuer|attribué)|""" +
            """(?:ho|abbiamo) (?:dovuto )?(?:dare|dato|assegnare|assegnato)) (?:your|votre|ta|(?:il|la) (?:suo|sua|""" +
            """tuo|tua)) (?:$CALLED_OFF_THING|spot|place|posto) (?:to |à |a )$FEW_WORDS(?:un')?(?:else|someone|""" +
            """somebody|another|quelqu'un|autre|qualcun|altr[oa])""",
        """(?:anderweitig|weiter) vergeben|(?:platz|termin|tisch) [^.!?]{0,20}?an jemand[^.!?]{0,30}? (?:gegangen|""" +
            """vergeben)""",
        """(?:pull|pulled|pulling|back|backing) out of|scrapp(?:ed|ing)|muss [^.!?]{0,30}?passen|l'impasse sur""",
        // Something came up.
        """something(?:'s| has)? come up""",
        """(?:is |are |has |have )?changed? (?:of |our |my )plans?""",
        """let(?:ting)? you down""",
        """dazwischen ?gekommen|planänderung""",
        """(?:j'ai|nous avons) (?:eu )?un (?:gros |petit )?(?:empêchement|imprévu|contretemps)""",
        """changement de programme|faux bond""",
        """(?:ho|abbiamo) (?:avuto )?un (?:imprevisto|contrattempo)|cambio di programma""",
    ).map(::asGivingUp)

/** What says by itself that the visit is off, also with a "no" or "nicht" of its own. */
private val SAID_OFF =
    listOf(
        """(?:können|kann)(?: wir| ich)? (?:ihre|eure|deine|ihren|euren|deinen) (?:feier|fest|reservierung|""" +
            """tisch|buchung) [^.!?]{0,30}?nicht (?:ausrichten|durchführen|annehmen|halten)""",
        """(?:there (?:are|is|will be) no|es gibt keine?n?|pas de|nessun[a]?|niente) $CALLED_OFF_THING""",
        // Needs another day.
        """(?<!may )(?<!might )needs? (?:$ANOTHER_TIME|(?:to be )?(?:re-?booked|re-?booking|re-?arranging))""",
        """(?:braucht|brauchen|benötigt|benötigen) (?:wir )?$FEW_WORDS(?:neuen|anderen) (?:termin|tag)""",
        """(?:il faut|il nous faut|devons|besoin d') ?(?:trouver |fixer )?(?:une )?(?:autre|nouvelle) date""",
        """(?:serve|occorre|dobbiamo trovare) (?:un'altra|una nuova) data""",
        """there (?:won't|will not|isn't|is not) (?:be )?(?:a |any )(?:\p{L}{1,12} )?$CALLED_OFF_THING""",
        // "Dr Lee can see you on Tuesday at 11am instead" is no new date yet, and the old one is gone.
        """(?<!you )(?:can|could|kann|können|peut|peux|pouvons|può|posso|possiamo) [^.!?]{0,60}?$NAMED_DAY""" +
            """[^.!?]{0,40}? (?:instead|stattdessen|à la place|plutôt|invece)""",
    ).map(::asGivingUp)

private fun asGivingUp(phrase: String): Regex = foldedRegex("""(?<![\p{L}])(?:$phrase)(?![\p{L}])""")

private val GIVEN_UP_STEMS =
    listOf("cancellation", "absage", "stornier", "abmeld", "annulation", "disdett", "cancellazion") +
        listOf("freed", "given away", "let go", "kalender", "terminplan", "freigegeb", "libere", "liberat") +
        listOf("give your", "gave your", "given your", " dare ") +
        listOf("to cancel", "removed", "deleted", "taken you", "ausgetragen", "herausgenomm", "abgemeld") +
        listOf("ausgebucht", "instead", "stattdessen", "la place", "plutot", "invece") +
        listOf("retire", "enleve", "raye", "desinscri", "tolt", "cancellat", "rimoss", "depennat") +
        listOf("come up", "plan", "you down", "zwischen", "empech", "imprev", "contretemps", "programm") +
        listOf("faux bond", "contrattemp", "need", "brauch", "benotig", "besoin", "autre date", "nouvelle date") +
        listOf("gone to", "gegangen", "out of", "scrapp", "passen", "impasse", "taken it", "given to") +
        listOf("vergeben", "attribu", "donne", "assegnat", " dat", " no ", "gibt kein") +
        listOf("pas de", "nessun", "niente") +
        listOf(" go", " up", " back", "rendu", "libere", "laisse", "lasciato", "disdetto", "nicht aus") +
        listOf("serve", "occorre", "dobbiamo", "there won't", "there will not", "there isn't", "there is not")
