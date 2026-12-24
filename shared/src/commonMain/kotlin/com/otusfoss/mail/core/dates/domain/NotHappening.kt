package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/** Whether [sentence] says that something does not take place, without a word for cancelled. */
internal fun saysDoesNotHappen(sentence: String): Boolean =
    (NOT_HAPPENING.containsMatchIn(sentence) && !isOnlyAFailure(sentence)) ||
        (VISIT_WORDS.containsMatchIn(sentence) && DROPS_OUT.containsMatchIn(sentence))

/** "Am 12. Mai fällt der Lift aus", "viele Züge fallen aus": no visit goes with it. */
internal fun isOnlyAFailure(sentence: String): Boolean =
    A_FAILURE.containsMatchIn(sentence) && !A_THING_OFF.containsMatchIn(sentence)

internal fun statesItDoesNotHappen(sentence: String): Boolean =
    sentence.statesAny(NOT_HAPPENING) || sentence.statesAny(DROPS_OUT)

/** A word, a day with its dots, or a time: "12.", "12.05.2027", "10.30". */
private const val TOKEN = """(?:\d{1,2}\.(?:\d{1,2}(?:\.(?:\d{4}|\d\d)?)?)?|[^ .!?]{1,20})"""

/** What stands between the parts of a verb: "fällt | Ihr Termin am Mittwoch, 12. Mai um 10 Uhr | aus". */
private const val PARTED = """(?: $TOKEN){0,12}?"""

/** The end of a clause, where the second part of a parted verb stands. */
internal const val ENDS_HERE = """(?= ?(?:[.,;:!?)–—-]|$)| (?:und|weil|da|wegen|aber|denn|because|as|so|and|but) )"""

/** "Der Test fällt gut aus", "es fällt nichts aus". */
internal const val TURNS_OUT =
    """(?:nichts?|gut|besser|schlecht\p{L}{0,2}|positiv|negativ|höher|tiefer|kleiner|grösser)"""

/** "Call your lesson on 12 May off", and not "call us, the first visit is 20% off". */
private const val CALL_THE_VISIT =
    """call(?:ing)? (?:your|the|our|this|today's|tomorrow's) (?:\p{L}{1,14} ){0,2}?$CALLED_OFF_THING"""

private val A_FAILURE =
    foldedRegex(
        """(?<![\p{L}])(?:lift|aufzug|fahrstuhl|rolltreppe|strom|(?:warm)?wasser|heizung|internet|telefon|""" +
            """wlan|netz|(?:die|viele|einige|einzelne|mehrere|manche|zahlreiche) (?:züge|""" +
            """busse|trams|bahnen|flüge|strassenbahnen|verbindungen))(?![\p{L}])""",
    )

/** What does not take place, in the four languages. A delay is none of these: the day stands. */
private val NOT_HAPPENING =
    foldedRegex(
        """(?<![\p{L}])(?:""" +
            """(?:can ?not|can't|can no longer|could not|couldn't|will not|won't|will no longer|is not|isn't|""" +
            """are not|aren't)(?: now| be| \p{L}{1,12}ly)? (?:go(?:ing)? ahead|take place|taking place|""" +
            """happen(?:ing)?|honou?red)|""" +
            """(?:flight|flug|train|coach|ferry|service|vol|volo)(?: $TOKEN){0,6}? """ +
            """(?:will not|won't|is not|isn't)(?: be)? (?:operat(?:e|ing)|running)|""" +
            """(?:kann|können|wird|werden)$PARTED nicht(?: mehr)? stattfinden|""" +
            """(?:findet|finden)$PARTED nicht(?: mehr)? statt|""" +
            """(?:fällt|fallen)(?:(?! $TURNS_OUT )(?: $TOKEN)){0,4}? aus|""" +
            """(?:fällt|fallen)(?:(?! $TURNS_OUT )(?: $TOKEN)){5,12}? aus$ENDS_HERE|""" +
            """sagen?(?! sie(?![\p{L}]))$PARTED ab$ENDS_HERE|""" +
            """$CALL_THE_VISIT$PARTED off$ENDS_HERE|klappt(?: $TOKEN){0,3}? nicht|""" +
            """ne (?:pourra|pourront|peut|peuvent)(?: \p{L}{1,14}ment)? (?:pas|plus) """ +
            """(?:avoir lieu|être (?:honorée?|maintenue?))|""" +
            """n'au(?:ra|ront|rait)(?: \p{L}{1,14}ment)? (?:pas|plus) lieu|""" +
            """non (?:potra(?:nno)? (?:(?:avere|aver) (?:piu )?luogo|svolgersi|tenersi)|""" +
            """avra(?:nno)? (?:piu )?luogo|""" +
            """si terra(?:nno)?)|e saltat[oa]|""" +
            """salta(?:no)? (?:(?:il|la|lo|i|le|gli) |l')(?:\p{L}{1,10} ){0,2}?$CALLED_OFF_THING)(?![\p{L}])""",
    )

/** "entfällt" also speaks of a fee, so it counts only beside a word for the visit. */
internal val DROPS_OUT = foldedRegex("""(?<![\p{L}])(?:entfällt|entfallen)(?![\p{L}])""")
