package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import kotlinx.datetime.LocalDate

/*
 * "As discussed, we'll see you on Thursday 4 February" gives the visit another day and says nothing of
 * the old one. The new day may be in words that the finder does not know, and the old one is wrong
 * all the same.
 */

/** What [sentences] take back by giving the visit another day: any day but that one. */
internal fun daysReplaced(
    sentences: List<Said>,
    arrived: LocalDate,
): List<Withdrawal> {
    val agreed by lazy { sentences.any { AGREED_ANEW.containsMatchIn(it.words) } }
    // The time of a sign-in or an invoice is "now" too, so a clock alone needs a visit or a move.
    val visit by lazy { speakOfMeeting(sentences) || sentences.any { putsItOff(it.words) } }
    return sentences
        .filter { it.days.isNotEmpty() }
        .filterNot { ONLY_POSSIBLE.containsMatchIn(it.words) || TAKEN_BY_NOW.containsMatchIn(it.words) }
        .filter { givesAnotherDay(it.words, { agreed }, { visit }) }
        .filterNot { saysTheReadersStands(listOf(it)) || callsOffItsDay(it, arrived) }
        .mapNotNull { it.days.singleOrNull() }
        .mapNotNull { possibleDays(it.date, arrived, DateKind.Event)?.singleOrNull() }
        .distinct()
        .map { Withdrawal(DateKind.Event, moved = true, except = it) }
}

/** "Your flight on 12 March is now cancelled" takes back that day and gives no other. */
private fun callsOffItsDay(
    said: Said,
    arrived: LocalDate,
): Boolean = saysCalledOff(said.words) && Taken.of(listOf(said), arrived).days.isNotEmpty()

/** Whether [text], folded, may hold such a sentence, so that most mails are not read for it. */
internal fun mayGiveAnotherDay(text: String): Boolean =
    text.any(Char::isDigit) && (ANEW.containsMatchIn(text) || AGREED_ANEW.containsMatchIn(text))

private fun givesAnotherDay(
    sentence: String,
    agreed: () -> Boolean,
    visit: () -> Boolean,
): Boolean =
    (ANEW.containsMatchIn(sentence) || agreed()) &&
        (
            MEETS.containsMatchIn(sentence) || comesAnotherDay(sentence) ||
                (NAMES_AN_HOUR.containsMatchIn(sentence) && visit())
        ) &&
        !sentence.endsWith('?') &&
        !sentence.isSupposed() &&
        !AN_OFFER.containsMatchIn(sentence) &&
        !BY_THEN.containsMatchIn(sentence) &&
        !AS_WELL.containsMatchIn(sentence)

/** Whether [sentences] speak of meeting the reader, which a new time alone does not say. */
internal fun speakOfMeeting(sentences: List<Said>): Boolean {
    val namesAVisit = sentences.any { VISIT_NOUN.containsMatchIn(it.words) }
    return sentences.any { speaksOfMeeting(it.words, namesAVisit) }
}

private fun speaksOfMeeting(
    sentence: String,
    namesAVisit: Boolean,
): Boolean =
    MEETS.containsMatchIn(sentence) ||
        comesAnotherDay(sentence) ||
        (AGREED_ANEW.containsMatchIn(sentence) && (namesAVisit || !A_CHANGE.containsMatchIn(sentence))) ||
        THE_READERS_OWN.containsMatchIn(sentence) ||
        saysItIsGivenUp(sentence)

/** "We have made a change to your privacy settings" agrees on nothing by itself. */
private val A_CHANGE = foldedRegex("""chang|änder|modifi|cambi""")

/** "Your appointment is on 9 February but is now full" speaks of the day that stood. */
private val TAKEN_BY_NOW =
    foldedRegex(
        """(?<![\p{L}])(?:full|fully booked|booked out|sold out|ausgebucht|ausverkauft|complet|complète|""" +
            """completo|esaurito)(?![\p{L}])""",
    )

/** "I could see you on Tuesday instead" offers a day and gives none. "I can't" offers nothing. */
private val ONLY_POSSIBLE =
    foldedRegex(
        """(?<![\p{L}])(?:can(?!')|could|$MAY_VERB|might|kann|können|könnte[nt]?|peut|pouvons|pourrait|pourrions|""" +
            """può|posso|possiamo|potrei|potremmo)(?![\p{L}])""",
    )

/** "That works for me. So it's Thursday 11 February at 11", "we had to make a change to your visit". */
internal val AGREED_ANEW =
    foldedRegex(
        """(?<![\p{L}])(?:(?:works|fine|good|ok|okay) (?:for|with|by) (?:me|us)|suits (?:me|us)|""" +
            """passt (?:mir|uns|für mich)|dann (?:also )?neu|ce sera donc|""" +
            """ça me va|ça nous va|me convient|mi va bene|ci va bene|""" +
            """(?:make|made) (?:a |some )?changes? to your|(?:mussten|müssen|haben) [^.!?]{0,40}?(?:geändert|""" +
            """ändern)|""" +
            """(?:dû|devons|avons) (?:modifier|modifié|changer|changé)|(?:dovuto|dobbiamo|abbiamo) """ +
            """(?:modificare|modificato|cambiare|cambiato))(?![\p{L}])""",
    )

internal val NAMES_AN_HOUR =
    foldedRegex(
        """(?<![\p{L}])(?:at|um|à|alle|ore|gegen)(?: \p{L}{1,8})? \d{1,2}(?!\d)|(?<!\d)\d{1,2}(?:[:.]\d{2} ?uhr|""" +
            """ uhr| ?h(?![\p{L}])|""" +
            """:\d{2})""",
    )

private val ANEW =
    foldedRegex(
        """(?<![\p{L}])(?:$PUT_OFF|instead(?! of)|now|new (?:time|date|day|slot)|""" +
            """as (?:discussed|agreed)|rather than|""" +
            """stattdessen|neue[nr]?|neu|nun|jetzt|wie [^.!?,]{0,20}?(?:besprochen|vereinbart|abgemacht)|""" +
            """à la place|plutôt|finalement|désormais|comme (?:convenu|discuté)|nouvel(?:le)?|nouveau|""" +
            """invece|ora|come (?:d'accordo|concordato|convenuto)|nuov[oa])(?![\p{L}])""",
    )

internal val MEETS =
    foldedRegex(
        """(?<![\p{L}])(?:(?:see|meet|expect|have|book(?:ed)?|put) you|see each other|you(?:'re| are) (?:in|down)|""" +
            """(?:sehen|treffen) (?:wir )?(?:uns|sie|dich)|erwarten? (?:wir |ich )?(?:sie|dich|euch)|""" +
            """(?:vous|te) (?:recev|attend|voi|verr)\p{L}{1,6}|on se voit|(?:la|ti|vi) (?:aspett|ved|""" +
            """ricev)\p{L}{1,6}|""" +
            """ci vediamo|(?:your|ihr|dein|votre|ton|(?:il|la) (?:suo|sua|tuo|""" +
            """tua)) (?:\p{L}{1,14} )?$CALLED_OFF_THING)""" +
            """(?![\p{L}])""",
    )

private val BY_THEN =
    foldedRegex(
        """(?<![\p{L}])(?:by|before|until|till|from|since|bis|vor|ab|seit|spätestens|avant|jusqu'au|dès|depuis|""" +
            """à partir|entro|prima|dal|da)(?: (?:the|zum|dem|le|il|du))?(?: \p{L}{2,12},?)? \d""",
    )

/** Another visit beside the first: "your next one is on 4 February". */
private val AS_WELL =
    foldedRegex(
        // German "dann also neu" says "so", and no second visit.
        """(?<![\p{L}])(?:(?<!dann )also(?! (?:neu|neue[rnm]?|nun|am|dann|der|bis|um)(?![\p{L}]))|""" +
            """as well|too|next|second|follow-up|further|additional|auch|zusätzlich|nächste[nrs]?|""" +
            """zweite[nrs]?|weitere[nrs]?|aussi|également|prochaine?|deuxième|anche|prossim[oa]|second[oa])""" +
            """(?![\p{L}])""",
    )
