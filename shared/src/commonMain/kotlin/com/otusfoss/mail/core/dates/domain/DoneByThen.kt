package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.foldedRegex

/**
 * Whether what [said] asks for from [request] on is done once, by the date that the phrase at [place]
 * leads to, and does not go on until it: "please keep the drive clear before". German "bis" is
 * "until" as well as "by", so beside it the act has to be a known one: "Bitte senden Sie … bis", and
 * not "Bitte parken Sie … bis".
 */
internal fun isDoneByThen(
    said: String,
    request: IntRange,
    place: Int,
): Boolean {
    val end = REASON.find(said, place)?.range?.first ?: said.length
    val asked = said.substring(minOf(request.first, place), end)
    val german = UNTIL_OR_BY.matchesAt(said, place)
    // Only German puts its verb behind the limit, where the others start another clause.
    val act = if (german || request.first > place) asked else said.substring(request.first, place)
    // "Meldet euch bitte bis …": the verb opens the clause, before the "bitte".
    val clause = said.substring(clauseStart(said, minOf(request.first, place)), end)
    return (!GOES_ON.containsMatchIn(act) || ACTS.containsMatchIn(act)) &&
        (!german || DONE_ONCE.containsMatchIn(clause))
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
    foldedRegex(
        """(?<![\p{L}])(?:\p{L}{0,6}(?:bewahr|behalt|bleib|geduld)|(?:warten?|niemand|keep|stay|remain|nobody|""" +
            """no one|garder|gardez|conserver|conservez|rester|restez|personne|""" +
            """laisse[rz] $SAME_SENTENCE{0,40}?libre|""" +
            """conservare|tenere|restare|rimanere|nessuno|lasciare $SAME_SENTENCE{0,40}?liber[oa])(?![\p{L}]))""",
    )
