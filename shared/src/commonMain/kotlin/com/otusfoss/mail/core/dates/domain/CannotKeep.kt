package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * A visit that somebody on the sender's side cannot keep: "we cannot see you", "the engineer won't be
 * able to attend your appointment", "I can't make tomorrow".
 */

/** Whether this folded sentence says so. The visit does not take place, so booking data is wrong too. */
internal fun saysCannotKeep(sentence: String): Boolean {
    val said = sentence.withDaysSpoken()
    // Few sentences hold these words, so they are looked for before the many names of a booking.
    return (
        CANNOT.findAll(said).filterNot { said.isForReaders(it) } +
            CANNOT_GERMAN.findAll(said).filter { THIRD_PERSON.matchesAt(it.value, 0) || said.hasGermanSender(it) }
    ).any { said.statesUpToItsClause(it.factRange()) } &&
        !ONLY_PARTLY.containsMatchIn(said) &&
        (namesABooking(said) || namesOurs(said))
}

/** What follows the clause is a reason, and "uns fehlt noch ein Teil" is no part paid. */
private fun String.statesUpToItsClause(fact: IntRange): Boolean {
    val end = indexOf(',', fact.last).takeIf { it >= 0 } ?: length
    return !endsWith('?') && take(end).states(fact)
}

/** Each written date read as "today", so that what is said of a named day is said of a written one too. */
internal fun String.withDaysSpoken(): String {
    // A written date has a digit, so most sentences need no reading.
    if (none { it.isDigit() }) return this
    return writtenDates(this, this).asReversed().fold(this) { said, date -> said.replaceRange(date.range, "today") }
}

/** "Not before noon" and "not by car" leave the visit: only the hour or the way changes. */
internal val ONLY_PARTLY =
    foldedRegex(
        """(?<![\p{L}])(?:(?:before|after|until|vor|nach|bis|avant|après) (?:\d{1,2}(?!\d)|noon|midday|midi|""" +
            """mittag)|prima (?:delle|di)|dopo le|by car|mit dem (?:auto|zug|velo|rad)|en voiture|""" +
            """in (?:macchina|auto))(?![\p{L}])""",
    )

/** These say who it is themselves, so "wir" or "ich" need not stand by them. */
private val THIRD_PERSON = Regex("""(?:kann|schafft) """)

/** A day as people say it, in the four languages. */
internal const val NAMED_DAY =
    """(?:today|tomorrow|tonight|this (?:morning|afternoon|evening)|(?:mon|tues|wednes|thurs|fri|satur|sun)day|""" +
        """heute|morgen|übermorgen|(?:mon|diens|donners|frei|sams|sonn)tag|mittwoch|aujourd'hui|demain|""" +
        """lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|oggi|domani|lunedì|martedì|mercoledì|giovedì|""" +
        """venerdì|sabato|domenica)"""

/** "We can't see you on our list" is about the list. */
internal const val NOT_ON_A_LIST = """(?! (?:on|in) (?:our|the|my)(?![\p{L}]))"""

private const val EN_CANNOT =
    """(?:cannot|can't|can not|can no longer|unable to|not able to|won't be able to|will not be able to|""" +
        """no longer able to)"""
private const val FR_CANNOT =
    """(?:ne (?:pouvons|pourrons|peux|pourrai|peut|pourra)(?: \p{L}{1,16}){0,2}? |""" +
        """(?:sommes|suis|est) dans l'impossibilité (?:de |d')|""" +
        """ne (?:sommes|serons|suis|serai|est|sera)(?: \p{L}{1,16})? (?:pas|plus) en mesure (?:de |d'))"""
private const val IT_CANNOT =
    """(?:non (?:possiamo|posso|può|potremo|potrò|potrà|riusciamo a|riesco a|riesce a)(?: \p{L}{1,16}){0,2}? )"""

private val CANNOT =
    foldedRegex(
        """(?<![\p{L}])(?:($EN_CANNOT (?:(?:see|visit) you$NOT_ON_A_LIST|(?:keep|hold|honou?r|make|make it to|""" +
            """attend)$THE_VISIT))|""" +
            """($EN_CANNOT (?:do|make|come)(?: it)?(?: on| for| over)?(?: the)? $NAMED_DAY)|""" +
            """((?:nobody|no one) (?:will(?: be)?|can|is) com(?:e|ing)(?: on)?(?: the)? $NAMED_DAY)|""" +
            """$NAMED_DAY (?:je )?((?:$FR_CANNOT|$IT_CANNOT)veni(?:r|re))|""" +
            """($FR_CANNOT(?:maintenir|assurer|honorer|vous recevoir|""" +
            """(?:venir|passer)(?: chez (?:vous|toi))?(?: le)? $NAMED_DAY))|""" +
            """(ne (?:serai|serons|sera) pas là(?: le)? $NAMED_DAY)|""" +
            """($IT_CANNOT(?:rispettare|mantenere|riceverla|riceverti|ricevere|vederla|vederti|""" +
            """venire da (?:lei|voi|te)|venire $NAMED_DAY))|""" +
            """$NAMED_DAY (non (?:passer(?:à|ò|emo)|(?:posso|possiamo|riesco|riusciamo) più(?![^.,!])))|""" +
            """(non passer(?:à|ò|emo)(?: il)? $NAMED_DAY))""" +
            """(?![\p{L}])""",
    )

/** "You have to cancel", "guests who cannot attend": what a rule says about readers, not news about the visit. */
internal fun String.isForReaders(match: MatchResult): Boolean = READERS.containsMatchIn(take(match.range.first))

private val READERS =
    Regex(
        """(?<![\p{L}])(?:you|who|that|they|anyone|everyone|guests|patients|clients|customers|members)""" +
            """(?:'re|'ll)?(?: (?!(?:we|i)(?![\p{L}]))\p{L}{1,14}){0,2} ?$""",
    )

private const val DE_KEEP =
    """(?:wahrnehmen|einhalten|halten|durchführen|anbieten|empfangen|behandeln|bedienen|(?:vorbei)?kommen)"""

/** "Können Sie den Termin nicht wahrnehmen?" asks the reader. */
private val CANNOT_GERMAN =
    foldedRegex(
        """(?<![\p{L}])(?:((?:kann|können|konnte|konnten)(?! (?:sie|du|man)(?![\p{L}]))${GAP}nicht$GAP$DE_KEEP)|""" +
            """(nicht (?:mehr )?$DE_KEEP (?:kann|können|konnte|konnten))|""" +
            """(schaff(?:e|t|en)?(?: (?:wir|ich))? es$GAP$NAMED_DAY$GAP(?:nicht|nimmer)))(?![\p{L}])""",
    )

/** What a sentence without a word for the visit does to the reader: "we can't see you". */
internal val TAKES_YOU =
    foldedRegex(
        """(?<![\p{L}])(?:(?:see|visit) you(?! go(?![\p{L}]))$NOT_ON_A_LIST|""" +
            """(?:do|make|come|coming)(?: it)?(?: on| for| over)?(?: the)? $NAMED_DAY|""" +
            """vous recevoir|(?:venir|passer)(?: chez (?:vous|toi))?(?: le)? $NAMED_DAY|(?:serai|serons) pas là|""" +
            """riceverla|riceverti|vederla|vederti|venire $NAMED_DAY|venire da (?:lei|voi|te)|""" +
            """non passer(?:à|ò|emo)|$NAMED_DAY non (?:posso|possiamo)|""" +
            """$NAMED_DAY (?:je )?(?:ne|non)(?![\p{L}])[^.!?]{0,30}? venire?|""" +
            """(?:sie|dich|euch)(?![\p{L}])[^.!?]{0,40}?(?:empfangen|behandeln|bedienen)|""" +
            """(?:ihnen|dir|euch)(?![\p{L}])[^.!?]{0,40}?(?:absagen|abzusagen)|""" +
            """$NAMED_DAY(?![\p{L}])[^.!?]{0,40}?(?:vorbei)?kommen|schaff(?:e|t|en)?(?: (?:wir|ich))? es)""" +
            """(?![\p{L}])""",
    )
