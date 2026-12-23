package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import kotlinx.datetime.LocalDate

/*
 * "That works for me, so it's Thursday 11 February at 11": a mail that gives a visit another day, in
 * words that no phrase for a date knows. The day that takes the older one back is then the mail's own.
 */

/** The one new day that [lines] give a visit, with its time when one stands there. */
internal fun newDayMentions(
    lines: List<DateLine>,
    context: SourceContext,
): List<Mention> {
    val day = newDayOf(lines, context) ?: return emptyList()
    return listOfNotNull(lines.firstNotNullOfOrNull { it.mentionOfNewDay(setOf(day), context) })
}

private fun newDayOf(
    lines: List<DateLine>,
    context: SourceContext,
): LocalDate? {
    val all = lines.takeIf { read -> read.any { mayGiveAnotherDay(it.folded) } }?.said().orEmpty()
    // The time of a sign-in is "new" too, so the mail has to speak of meeting the reader.
    val moves = all.any { speaksOfMeeting(it.words) } && !leavesTheDayOpen(all.map { it.words })
    return all
        .takeIf { moves }
        .orEmpty()
        .filterNot { ONLY_POSSIBLE.containsMatchIn(it.words) || TAKEN_BY_NOW.containsMatchIn(it.words) }
        .let { daysReplaced(it, context.arrived) }
        .mapNotNull { it.except }
        .singleOrNull()
        // "Your flight on 12 February is now cancelled" names its day anew and gives none.
        ?.takeUnless { saysOff(context.subject, lines, context.arrived).takes(setOf(it)) }
}

private fun speaksOfMeeting(sentence: String): Boolean =
    MEETS.containsMatchIn(sentence) ||
        comesAnotherDay(sentence) ||
        AGREED_ANEW.containsMatchIn(sentence) ||
        THE_READERS_OWN.containsMatchIn(sentence) ||
        saysItIsGivenUp(sentence)

private fun DateLine.mentionOfNewDay(
    day: Set<LocalDate>,
    context: SourceContext,
): Mention? {
    val date = dates.firstOrNull { possibleDays(it, context.arrived, DateKind.Event) == day } ?: return null
    val start = minOf(sentence(date.range).first, date.range.first)
    return mention(date, Cue(DateKind.Event, start until date.range.first, anew = true), follows = false, context)
}

/** "Your appointment is on 9 February but is now full" speaks of the day that stood. */
private val TAKEN_BY_NOW =
    foldedRegex(
        """(?<![\p{L}])(?:full|fully booked|booked out|sold out|ausgebucht|ausverkauft|complet|complète|""" +
            """completo|esaurito)(?![\p{L}])""",
    )

/** "I could see you on Tuesday instead" offers a day and gives none. */
private val ONLY_POSSIBLE =
    foldedRegex(
        """(?<![\p{L}])(?:can|could|$MAY_VERB|might|kann|können|könnte[nt]?|peut|pouvons|pourrait|pourrions|""" +
            """può|posso|possiamo|potrei|potremmo)(?![\p{L}])""",
    )
