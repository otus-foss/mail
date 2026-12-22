package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * A visit that somebody on the sender's side cannot keep: "we cannot see you", "the engineer won't be
 * able to attend your appointment", "I can't make tomorrow".
 */

/** Whether this folded sentence says so. The visit does not take place, so booking data is wrong too. */
internal fun saysCannotKeep(sentence: String): Boolean =
    (namesABooking(sentence) || namesOurs(sentence)) &&
        (
            CANNOT.findAll(sentence).filterNot { sentence.isForReaders(it) } +
                CANNOT_GERMAN.findAll(sentence).filter { it.value.startsWith("kann ") || sentence.hasGermanSender(it) }
        ).any { sentence.states(it.factRange()) }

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
        """(?<![\p{L}])(?:($EN_CANNOT (?:see you$NOT_ON_A_LIST|(?:keep|hold|honou?r|make|make it to|""" +
            """attend)$THE_VISIT))|""" +
            """($EN_CANNOT (?:do|make|come)(?: it)?(?: on| for| over)? $NAMED_DAY)|""" +
            """$NAMED_DAY (?:je )?((?:$FR_CANNOT|$IT_CANNOT)veni(?:r|re))|""" +
            """($FR_CANNOT(?:maintenir|assurer|honorer|vous recevoir|venir(?: chez vous)? $NAMED_DAY))|""" +
            """($IT_CANNOT(?:rispettare|mantenere|riceverla|riceverti|ricevere|vederla|vederti|venire $NAMED_DAY)))""" +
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
    """(?:wahrnehmen|einhalten|halten|durchführen|anbieten|empfangen|behandeln|bedienen|kommen)"""

/** "Können Sie den Termin nicht wahrnehmen?" asks the reader. */
private val CANNOT_GERMAN =
    foldedRegex(
        """(?<![\p{L}])(?:((?:kann|können|konnte|konnten)(?! (?:sie|du|man)(?![\p{L}]))${GAP}nicht$GAP$DE_KEEP)|""" +
            """(nicht (?:mehr )?$DE_KEEP (?:kann|können|konnte|konnten))|""" +
            """(schaffen?(?: (?:wir|ich))? es$GAP$NAMED_DAY$GAP(?:nicht|nimmer)))(?![\p{L}])""",
    )

/** What a sentence without a word for the visit does to the reader: "we can't see you". */
internal val TAKES_YOU =
    foldedRegex(
        """(?<![\p{L}])(?:see you(?! go(?![\p{L}]))$NOT_ON_A_LIST|(?:do|make|come)(?: it)?(?: on| for|""" +
            """ over)? $NAMED_DAY|""" +
            """vous recevoir|venir(?: chez vous)? $NAMED_DAY|riceverla|riceverti|vederla|vederti|venire $NAMED_DAY|""" +
            """$NAMED_DAY (?:je )?(?:ne|non)(?![\p{L}])[^.!?]{0,30}? venire?|""" +
            """(?:sie|dich|euch)(?![\p{L}])[^.!?]{0,40}?(?:empfangen|behandeln|bedienen)|""" +
            """(?:ihnen|dir|euch)(?![\p{L}])[^.!?]{0,40}?(?:absagen|abzusagen)|""" +
            """$NAMED_DAY(?![\p{L}])[^.!?]{0,40}?kommen|schaffen?(?: (?:wir|ich))? es)(?![\p{L}])""",
    )
