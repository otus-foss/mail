package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/**
 * German "bis" is "until" as well as "by". A request before it names a deadline only when what it
 * asks for is done once: "Bitte senden Sie … bis", and not "Bitte parken Sie … bis". True for every
 * other phrase at [place], and [request] is where [said] starts to ask.
 */
internal fun isDoneByThen(
    said: String,
    request: IntRange,
    place: Int,
): Boolean {
    if (!UNTIL_OR_BY.matchesAt(said, place)) return true
    val end = REASON.find(said, place)?.range?.first ?: said.length
    val asked = said.substring(minOf(request.first, place), end)
    return DONE_ONCE.containsMatchIn(asked) && !GOES_ON.containsMatchIn(asked)
}

private val UNTIL_OR_BY = foldedRegex("""(?<!spätestens )bis(?![\p{L}])(?! spätestens)""")

/** What follows gives the reason and names somebody else's act: "…, damit wir liefern können". */
private val REASON = foldedRegex("""[;!?]|(?<![\p{L}])(?:damit|sodass|so dass|weil|dann)(?![\p{L}])""")

/** Stems, since the verb may be parted, an infinitive, or a noun: "um Zusendung". */
private val DONE_ONCE =
    foldedRegex(
        """(?<![\p{L}])(?:\p{L}{0,12}(?:zahl|überweis|begleich|send|sandt|schick|liefer|bring|meld|antwort|""" +
            """reich|unterschr|zeichn|füll|erledig|bestätig|registrier|prüf|kontrollier|wähl|auswahl|vereinbar|""" +
            """räum|entfern|veranlass|verlänger|ergänz|klär|erneuer|aktualisier|änder|erfass|übermittel|""" +
            """entricht|beantrag|entscheid|zukomm|nachricht|rückgabe|abgabe|zurück(?![\p{L}])|leisten|leistung)|""" +
            """(?:ab|zurück|an|bekannt|ein|heraus|frei|weiter)?(?:zu)?(?:geben|gib|gebt)(?![\p{L}])|""" +
            """(?:vor|hinter|bei|ein|dar)?(?:zu)?leg(?:en|t|e)?(?![\p{L}])|(?:ab|nach|ein)?(?:zu)?hol(?:en|t|e)|""" +
            """(?:ein|be)?werf|wirf|(?:mit)?(?:zu)?teil(?:en|t|e|ung)(?![\p{L}])|sag(?:en|t)? (?:sie |uns|mir)|""" +
            """nenn|(?:hoch)?(?:zu)?laden|bescheid|kontakt|stellung|(?:fertig|bereit|sicher|zu)(?:zu)?stell|""" +
            """ein(?:zu)?trag|(?:tragen|tragt|trage?) (?:sie |dich |euch )?(?:sich )?[^.!?]{0,60} ein(?![\p{L}])|""" +
            """ab(?:zu)?lesen|lesen sie [^.!?]{0,60} ab(?![\p{L}]))""",
    )

/** These last until the day, whatever paper or payment they speak of. */
private val GOES_ON =
    foldedRegex("""(?<![\p{L}])\p{L}{0,6}(?:bewahr|behalt|bleib|geduld|wart(?:e|en|et)(?![\p{L}]))""")
