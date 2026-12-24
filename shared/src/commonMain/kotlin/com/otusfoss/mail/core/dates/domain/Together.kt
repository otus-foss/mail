package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.foldedRegex

/*
 * A visit said by what its people do: the sender and the reader meet, the sender comes, or does the
 * thing. "We" and "I" are the sender's, so nobody has to be named. Only small words may stand
 * between what is done and its day, so "I'll come to London on" and "I'm sitting my exam on" are
 * none. A restated booking is read the same way: "Your new time is".
 */

/** Words that say when or how, and name nobody and nowhere. */
private const val SMALL =
    """(?:(?:dafür|dann|also|doch|wieder|nun|erst|schon|am|den|der|diesen|nächsten|kommenden|then|on|again|""" +
        """so|next|this|just|donc|alors|du coup|le|ce|quindi|allora|poi|il|pure|per|prochain|$WEEKDAY_WORDS)""" +
        """[ ,]+){0,5}$"""

private val MEET =
    beforeItsDay(
        """treffen wir uns|wir treffen uns|wir sehen uns|sehen wir uns|ich treffe (?:dich|sie|euch)|""" +
            """on se (?:retrouve|voit)|nous nous (?:retrouvons|voyons)|retrouvons-nous|je (?:vous|te) retrouve|""" +
            """ci (?:vediamo|troviamo|incontriamo)|we(?:'ll| will)? meet|let's meet|i(?:'ll| will) meet you""",
    )

/** "Passiamo a montarle martedì": what the sender comes for stands between the coming and the day. */
private const val FOR_WHAT =
    """(?: (?:a|per) (?:montar|install|ripar|sostitu|ritirar|consegnar|misurar)\p{L}{0,4}| (?:poser|installer|""" +
        """monter|réparer|remplacer|chercher|prendre)(?: (?:les?|la|vos|votre|l') ?\p{L}+)?)?"""

private val COME =
    beforeItsDay(
        """(?:(?:ich|wir) komm(?:e|en)|komme ich|kommen wir|je (?:passe|passerai|viens|viendrai)|""" +
            """nous (?:passons|passerons|venons|viendrons)|passo|passerò|passiamo|passeremo|vengo|verrò|""" +
            """veniamo|verremo|i(?:'ll| will) come|we(?:'ll| will) come|""" +
            """i(?:'ll| will) (?:pop|drop|be) (?:round|over|by))$FOR_WHAT""",
    )

/** "Sie kommen am Dienstag zu uns": the reader comes to the sender. */
private val YOU_COME =
    beforeItsDay(
        """(?:sie kommen|du kommst|ihr kommt|vous venez|tu viens|lei viene|vieni|venite|you(?:'re| are) coming)""" +
            """(?:(?: donc| also| dann)? (?:zu uns|chez nous|da noi|to us))?""",
    )

private val TO_THE_SENDER = foldedRegex("""(?<![\p{L}])(?:zu uns|chez nous|da noi|to us|to see us)(?![\p{L}])""")

/** "Our first class is on": the course the reader has joined begins. */
private val OUR_FIRST =
    beforeItsDay(
        """(?:our|unsere?|notre|la nostra|il nostro) (?:first|erste[rns]?|premier|première|prim[ao]) """ +
            """(?:class|lesson|session|meeting|rehearsal|stunde|lektion|probe|training|kursabend|cours|séance|""" +
            """répétition|lezione|prova) (?:is(?: on)?|findet|ist(?: am)?|a lieu|è|sarà|will be(?: on)?)""",
    )

private val DO = beforeItsDay("""machen wir|wir machen|on fait|on fera|we(?:'ll| will) do|facciamo|faremo""")

private val RESTATED =
    beforeItsDay(
        """your new (?:time|date|slot) is|(?:ihr|dein) neuer (?:zeitpunkt|termin) ist|""" +
            """votre nouvel horaire est|il (?:suo|tuo) nuovo orario è""",
    )

private fun beforeItsDay(verbs: String): Regex = foldedRegex("""(?<![\p{L}])(?:$verbs)(?![\p{L}])[ ,]+$SMALL""")

/** What may follow the day when the sender comes: nothing, another clause, a purpose, or "to you". */
private val COMING_TO_THE_READER =
    foldedRegex(
        """^(?: uhr)?(?:[ .!:]*$|,| \(| (?:and|und|et|e) | (?:to (?:do|see|look|collect|take|measure|$JOB_VERBS)""" +
            """|pour (?:la|le|les|l'|faire|poser|installer|réparer|remplacer|monter|voir)|""" +
            """um $SAME_SENTENCE{0,40}?zu|per (?:(?:montar|install|ripar|sostitu)\p{L}+|il|la)|""" +
            """bei (?:ihnen|dir|euch)|vorbei|chez (?:vous|toi)|da (?:lei|te|voi)|round|over)""" +
            """(?![\p{L}]))""",
    )

/** "Wir treffen uns … mit der Bank" leaves the reader out. */
private val WITH_OTHERS = Regex("""^(?: uhr)? (?:mit|with|avec|con) """)

/** "Io e Marta ci vediamo": the sender meets the one named beside them. */
private val THE_TWO_OF_US =
    foldedRegex(
        """(?<![\p{L}])(?:(?:io e|moi et|i and|me and|ich und) \p{L}+|(?:e io|et moi|and i|und ich)(?![\p{L}]),?) """ +
            """(?:\p{L}+ ){1,5}$SAME_SENTENCE{0,30}$""",
    )

/** "Facciamo giovedì" settles a day only when it names the visit or points at what was agreed. */
private val AGREED =
    foldedRegex(
        """(?<![\p{L}])(?:as (?:you said|agreed|discussed)|wie (?:besprochen|vereinbart|abgemacht|gesagt)|""" +
            """comme (?:convenu|prévu)|come (?:d'accordo|concordato|(?:mi |ci )?(?:ha|hai|avete) detto))""" +
            """(?![\p{L}])""",
    )

/** Where [said] has named the old one and turns to the new one, or 0 where nothing is replaced. */
internal fun endOfReplaced(said: String): Int = REPLACED_BY.find(said)?.let { it.range.last + 1 } ?: 0

internal val REPLACED_BY =
    foldedRegex(
        """(?<![\p{L}])(?:replaced (?:by|with)|ersetzt durch|durch $SAME_SENTENCE{0,40}?ersetzt|""" +
            """remplacée? par|sostituit[oa] (?:da|con))(?![\p{L}])""",
    )

/** Whether [around] states a booking again, so its day outweighs the words that took the old one. */
internal fun restates(around: AroundDate): Boolean =
    RESTATED.containsMatchIn(around.lead) || endOfReplaced(around.head) > 0

/** Where in [around] the sentence has sender and reader together on its day, or restates a booking. */
internal fun saidTogether(around: AroundDate): IntRange? =
    with(around) {
        (
            MEET.find(lead)?.takeUnless { WITH_OTHERS.containsMatchIn(tail) || THE_TWO_OF_US.containsMatchIn(lead) }
                ?: COME.find(lead)?.takeIf { COMING_TO_THE_READER.containsMatchIn(tail) }
                ?: DO.find(lead)?.takeIf { VISIT_NOUN.containsMatchIn(all) || AGREED.containsMatchIn(all) }
                ?: YOU_COME.find(lead)?.takeIf { TO_THE_SENDER.containsMatchIn(all) }
                ?: OUR_FIRST.find(lead)
                ?: RESTATED.find(lead)
        )?.range
    }
