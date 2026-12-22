package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/**
 * What stands before a visit's date, all folded but the [middle], which is only in lowercase: the
 * [opening] of the sentence without a greeting, the [booked] words, the middle up to the date and
 * what comes [after] it.
 */
internal class BookingLead(
    opening: String,
    booked: String,
    middle: String,
    after: String,
) {
    private val confirms = CONFIRMS.containsMatchIn(opening)

    /**
     * "Your appointment", a confirmation of one or a booking that is settled, a sentence that opens
     * with the booking itself or says it goes ahead; not "our next course".
     */
    val isTheReaders =
        opening.isBlank() ||
            THE_NEW_ONE.matches(opening.trim()) ||
            confirms ||
            HAS.containsMatchIn(booked) ||
            YOURS.containsMatchIn("$opening $booked") ||
            SETTLED.containsMatchIn("$booked $middle") ||
            (!SENDERS_OWN.containsMatchIn(opening) && GOES_AHEAD.containsMatchIn(after))

    /**
     * Whether the sentence has said what it says before its date: a verb stands before it, the reader
     * "has" the visit, or the opening confirms it. "We confirm that your appointment on" has not,
     * since its verb is still to come.
     */
    val isStated =
        VERB.containsMatchIn("$booked $middle") ||
            HAS.containsMatchIn(booked) ||
            (confirms && !THAT.containsMatchIn(opening))

    /** "Your new appointment", which is where an old one went. */
    val saysNew = NEW.containsMatchIn(opening) || NEW.containsMatchIn(booked)
}

private val SETTLED =
    foldedRegex(
        """(?<![\p{L}])(?:scheduled|booked|confirmed|reserved|gebucht|geplant|reserviert|confirmee?|prevue?|""" +
            """fixee?|reservee?|confermat[oa]|fissat[oa]|prenotat[oa])(?![\p{L}])|bestätig""",
    )
private val CONFIRMS =
    foldedRegex(
        """(?<![\p{L}])(?:confirm|remind|forward|thank|good news|booked|bestätig|erinner|freuen|dank|hinweis|""" +
            """laden|invit|rappel|conferm|ricord|promemoria)""",
    )
private val YOURS =
    Regex(
        """(?<![\p{L}])(?:your|you|you're|you've|ihr\p{L}{0,2}|sie|dich|dir|dein\p{L}{0,2}|du|votre|vos|vous|ton|""" +
            """ta|tes|tu|tuo|tua|suo|sua|vostr\p{L}|ti|vi|lei|chez toi)(?![\p{L}])""",
    )
private val HAS =
    Regex(
        """(?<![\p{L}])(?:you have|you've got|you're booked|you are booked|sie haben|du hast|ihr habt|vous avez|""" +
            """tu as|ha un|hai un|avete un|will (?:visit|call|come)|besucht|kommt|passera|viendra|verra)(?![\p{L}])""",
    )

private val SENDERS_OWN = Regex("""(?<![\p{L}])(?:our|unser\p{L}{0,2}|notre|nos|nostr\p{L})(?![\p{L}])""")

/** "Die Führung am 9. Februar findet statt" tells someone who is coming. */
private val GOES_AHEAD =
    Regex("""(?<![\p{L}])(?:findet (?:wie geplant )?statt|(?:goes|will go) ahead|a bien lieu)(?![\p{L}])""")

/** "The new appointment" is the one that takes the place of the reader's. */
private val THE_NEW_ONE = Regex("""(?:the|il|le|der|die|das) (?:new|neue[rs]?|nouveau|nouvelle|nuov[oa])""")
private val THAT = Regex("""(?<![\p{L}])(?:that|dass|que|che)(?![\p{L}])""")
private val NEW =
    Regex("""(?<![\p{L}])(?:new|neue[rsn]?|neu|nouveau|nouvelle|nuov[oa])(?![\p{L}])""")
