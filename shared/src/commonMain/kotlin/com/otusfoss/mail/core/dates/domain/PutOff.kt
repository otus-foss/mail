package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * "On décale d'une semaine : je viendrai le 26 mai" puts a visit off to the day on which the sender
 * comes. Without the first half, the sender may come to lay new cables in the street.
 */

/** "Move that sofa", and not "move that to Friday". */
private const val A_THING = """(?!(?:to|by|back|forward|until|on|for|one)(?![\p{L}]))\p{L}"""

/** "On décale", "verschieben wir". */
internal const val PUT_OFF =
    """(?:(?:je |nous |on )?(?:décale|décalons|repousse|repoussons)|verschieben? (?:wir|ich)|""" +
        """(?:wir|ich) verschieben?|""" +
        """(?:let's|we'll|i'll|(?:have|need) to) (?:move|push|shift) """ +
        """(?:it|(?:this|that)(?! $A_THING)|your $CALLED_OFF_THING)|""" +
        """(?:spostiamo|rimandiamo|rinviamo|sposto|rimando)(?! (?:(?:il|la|lo|le|i|gli) |l')(?!$CALLED_OFF_THING)))"""

/** Whether the folded [sentence] puts a visit off. */
internal fun putsItOff(sentence: String): Boolean = PUTS_IT_OFF.containsMatchIn(sentence)

/** Whether the sender comes in this folded [clause]. */
internal fun senderComes(clause: String): Boolean = SENDER_COMES_THEN.containsMatchIn(clause)

/** Whether the folded [sentence] puts a visit off and says when the sender comes. A delivery is no visit. */
internal fun comesAnotherDay(sentence: String): Boolean =
    putsItOff(sentence) && senderComes(sentence) && !NO_VISIT.containsMatchIn(sentence)

/** "I'll email you on Friday" says when to expect news, and "I'll come on Friday" when to expect them. */
private const val COMING =
    """(?:come|be (?:there|over|round|along|back|with you|able to (?:come|make))|drop (?:by|in|round|over)|""" +
        """pop (?:in|by|round|over)|call (?:in|by|round|over)|stop by|swing by|see you|meet|visit|turn up|""" +
        """make it|do (?:it|that|them|the))"""

private val PUTS_IT_OFF = foldedRegex("""(?<![\p{L}])$PUT_OFF(?![\p{L}])""")

private val SENDER_COMES_THEN =
    foldedRegex(
        """(?:^|[:,;.-] ?|(?:and|so|und|also|et|donc|e|quindi) )(?:""" +
            """(?:i'll|i will|we'll|we will) (?:(?:then|now|instead|just|still) )?$COMING|""" +
            """(?:ich|wir) kommen?|(?:komme|kommen) (?:ich|wir)|""" +
            """je viendrai|je passerai|je viens|nous viendrons|nous passerons|on (?:vient|viendra|passera)|""" +
            """$IT_SENDER_COMES)(?![\p{L}])""",
    )
