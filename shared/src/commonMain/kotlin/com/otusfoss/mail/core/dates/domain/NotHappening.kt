package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/** Whether [sentence] says that something does not take place, without a word for cancelled. */
internal fun saysDoesNotHappen(sentence: String): Boolean =
    NOT_HAPPENING.containsMatchIn(sentence) ||
        (VISIT_WORDS.containsMatchIn(sentence) && DROPS_OUT.containsMatchIn(sentence))

internal fun statesItDoesNotHappen(sentence: String): Boolean =
    sentence.statesAny(NOT_HAPPENING) || sentence.statesAny(DROPS_OUT)

/** A word, or a day with its ordinal dot. */
private const val TOKEN = """(?:\d{1,2}\.|[^ .!?]{1,20})"""

/** What does not take place, in the four languages. A delay is none of these: the day stands. */
private val NOT_HAPPENING =
    foldedRegex(
        """(?<![\p{L}])(?:""" +
            """(?:can ?not|can't|can no longer|could not|couldn't|will not|won't|will no longer|is not|isn't|""" +
            """are not|aren't)(?: now| be| \p{L}{1,12}ly)? (?:go(?:ing)? ahead|take place|taking place|""" +
            """happen(?:ing)?|honou?red)|""" +
            """(?:flight|flug|train|coach|ferry|service|vol|volo)(?: $TOKEN){0,6}? """ +
            """(?:will not|won't|is not|isn't)(?: be)? (?:operat(?:e|ing)|running)|""" +
            """(?:kann|können|wird|werden)(?: $TOKEN){0,6}? nicht(?: mehr)? stattfinden|""" +
            """(?:findet|finden)(?: $TOKEN){0,6}? nicht(?: mehr)? statt|""" +
            // "Es fällt nichts aus" says the opposite.
            """(?:fällt|fallen)(?:(?! nichts? )(?: $TOKEN)){0,4}? aus|klappt(?: $TOKEN){0,3}? nicht|""" +
            """ne (?:pourra|pourront|peut|peuvent)(?: \p{L}{1,14}ment)? (?:pas|plus) """ +
            """(?:avoir lieu|être (?:honorée?|maintenue?))|""" +
            """n'au(?:ra|ront|rait)(?: \p{L}{1,14}ment)? (?:pas|plus) lieu|""" +
            """non (?:potra(?:nno)? (?:(?:avere|aver) (?:piu )?luogo|svolgersi|tenersi)|""" +
            """avra(?:nno)? (?:piu )?luogo|""" +
            """si terra(?:nno)?)|e saltat[oa])(?![\p{L}])""",
    )

/** "entfällt" also speaks of a fee, so it counts only beside a word for the visit. */
internal val DROPS_OUT = foldedRegex("""(?<![\p{L}])(?:entfällt|entfallen)(?![\p{L}])""")
