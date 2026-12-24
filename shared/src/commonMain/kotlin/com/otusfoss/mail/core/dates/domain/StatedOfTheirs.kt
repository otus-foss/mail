package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * "The interview will take place on …" says whose it is nowhere in the sentence. It is the reader's
 * when the mail says they booked or applied, and the sentence states the visit as a fact.
 */

/** Whether [said] states a visit that the mail of [context] has made the reader's. */
internal fun isStatedOfTheirs(
    said: String,
    context: SourceContext,
): Boolean = context.words.taken && STATED.containsMatchIn(said)

/** The visit first, as the one thing spoken of, then what happens to it. */
private val STATED =
    foldedRegex(
        """^ ?(?:(?:and|und|also|so),? )?""" +
            """(?:(?:the|your) (?:first )?|first |(?:der|die|das) (?:erste )?|""" +
            """(?:le |la |l')(?:premier |première )?|(?:il |la )(?:primo |prima )?)""" +
            """(?:\p{L}{2,14} )?(?:$THING_PATTERN)""" +
            """ (?:(?:itself )?(?:will )?(?:takes? place|be held)|is|will be|findet|ist|aura lieu|a lieu|est|""" +
            """sarà|si terrà|si svolgerà|è)(?![\p{L}])""",
    )
