package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * A visit read by the shape of its sentence, whatever other words stand there: it names something
 * one is booked for, that something is the reader's, it leads to one day still ahead at a time of
 * day, and nothing speaks against it. A sentence without a time is read by the stricter rule of
 * VisitSentence.kt.
 */

/** The visits that the sentences of this line state with a time. */
internal fun DateLine.shapeMentions(context: SourceContext): List<Mention> =
    dates.indices.filterNot(::crowded).mapNotNull { shapeMention(dates[it], context) }

/**
 * "Your appointment is booked." above a line that is only a date and a time: the two are read as one
 * sentence.
 */
internal fun sentenceAboveMentions(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> {
    val following =
        lines
            .drop(index + 1)
            .asSequence()
            .take(MOST_BLANKS + 2)
            .filter { it.text.isNotBlank() }
            .take(2)
            .toList()
    val value = following.firstOrNull()?.takeIf { it.isOnlyADayAndTime() }
    val above = lines[index]
    val last = above.sentenceAt(above.text.lastIndex)
    if (value == null || above.text.isBlank() || above.dates.any { it.range.first in last }) return emptyList()
    val said = above.text.substring(last).trimEnd(' ', '.', '!', ':')
    val rest = following.elementAtOrNull(1)?.text?.takeIf { goesRound(above.text, it) }
    return when {
        rest != null -> DateLine("$said ${value.text} $rest").mentionsRound(context)
        lines[index + 1] !== value -> emptyList()
        above.comesInstead(last) -> DateLine("$said: ${value.text}").movedTo(context)
        else -> DateLine("$said: ${value.text}").shapeMentions(context)
    }
}

private fun DateLine.mentionsRound(context: SourceContext): List<Mention> =
    shapeMentions(context) + homeMentions(context)

/**
 * "Den Termin müssen wir absagen. Dafür kommen wir in der Woche darauf:" over the new day. The line
 * has to call something off, or "dafür" is instead of nothing.
 */
private fun DateLine.comesInstead(last: IntRange): Boolean {
    val said = folded.substring(last).trimEnd()
    return said.endsWith(':') && COMING_INSTEAD.containsMatchIn(said) && !leavesTheMoveOpen(said) &&
        (!nothingIsOff(folded) || A_CALL_OFF_VERB.containsMatchIn(folded))
}

/** The one day of this line as where a visit went. */
private fun DateLine.movedTo(context: SourceContext): List<Mention> =
    dates
        .singleOrNull()
        ?.let { listOfNotNull(mention(it, Cue(DateKind.Event, it.range, anew = true), false, context)) }
        .orEmpty()

private val COMING_INSTEAD =
    foldedRegex(
        """(?<![\p{L}])(?:dafür|stattdessen|instead|à la place|invece) """ +
            """(?:kommen wir|komme ich|we(?:'ll| will) come|i(?:'ll| will) come|nous passerons|passiamo|veniamo)""" +
            """(?![\p{L}])""",
    )

private const val MOST_BLANKS = 2

/** Whether the sentence that [above] leaves open goes on in [below], after the date between them. */
private fun goesRound(
    above: String,
    below: String,
): Boolean = above.trimEnd().lastOrNull()?.isLetter() == true && below.trimStart().first().isLowerCase()

private fun DateLine.sentenceAt(place: Int): IntRange = sentence(place..place)

/** "le mardi 19 janvier 2027 à 11h30", "Thursday 21 January 2027, 10:40 am." */
private fun DateLine.isOnlyADayAndTime(): Boolean {
    val time = dates.singleOrNull()?.let { timeAfter(it.range.last) } ?: return false
    return folded.substring(0, dates.single().range.first).trim() in SMALL_LEADS &&
        folded.substring(time.end).all { it in CLOSING }
}

private fun DateLine.shapeMention(
    date: WrittenDate,
    context: SourceContext,
): Mention? {
    val around = sentence(date.range)
    val time = timeBeside(date, around)
    val said = folded.substring(around)
    val told = time != null || DAY_PART.containsMatchIn(said) || isAgreedAtHome(said)
    if (!told || !isTheOnlyDayAhead(date, around, context)) return null
    val cut = around(date, time, around).withoutWhatNotToBring()
    val written = text.substring(around)
    val visit =
        (
            VISIT_THING.find(
                said,
            ) ?: SOMEBODY_DOWN.find(said)
        )?.range?.takeIf { isTheReadersVisit(said, written, context) }
            ?: (saidTogether(cut) ?: gathering(cut))
                ?.takeIf { !context.words.advert && !isSomebodyElses(said, written) }
    return visit?.takeUnless { isDocumentDate(date) || speaksAgainst(cut) }?.let {
        val range = around.first + it.first..around.first + it.last
        val cue = Cue(DateKind.Event, range, time = time?.value, anew = restates(cut))
        mention(date, cue, range.first > date.range.first, context)
    }
}

/** Whether no other day still to come stands in the sentence [around] the date. */
private fun DateLine.isTheOnlyDayAhead(
    date: WrittenDate,
    around: IntRange,
    context: SourceContext,
): Boolean {
    // What stands before "replaced by" is the old day.
    val from = around.first + endOfReplaced(folded.substring(around))
    val ahead =
        dates
            .filter { it.range.first in from..around.last }
            .flatMap { possibleDays(it, context.arrived, DateKind.Event).orEmpty() }
            .filter { it >= context.arrived }
            .toSet()
    return ahead.size == 1 && possibleDays(date, context.arrived, DateKind.Event)?.all { it in ahead } == true
}

/**
 * A part of the day, or an hour by another clock, tells a visit's time as an hour does, though none
 * comes of it.
 */
private val DAY_PART =
    foldedRegex(
        """(?<![\p{L}])\p{L}{0,12}(?:vormittag|nachmittag|morgens|abends|in the (?:morning|afternoon)|""" +
            """dans la (?:matinee|apres-midi)|in mattinata|nel pomeriggio|""" +
            """um (?:halb|viertel)(?: vor| nach)? \p{L}+|""" +
            """at (?:half (?:past )?)?(?:one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)""" +
            """(?! (?:of|point|time|percent|%))|at (?:noon|midday)|à midi|um die mittagszeit|""" +
            """\d{1,2}(?:[:.]\d\d)? ?(?:uhr |am |pm )?(?:mez|mesz|cet|cest|gmt|bst|eastern|pacific)(?: time)?)""" +
            """(?![\p{L}])""",
    )

private const val CLOSING = " .!)|"
private val SMALL_LEADS = setOf("", "le", "am", "on", "um", "il", "on the")
