package com.otusfoss.mail.core.dates.domain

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
    val value = lines.getOrNull(index + 1)?.takeIf { it.isOnlyADayAndTime() } ?: return emptyList()
    val above = lines[index]
    val last = above.sentenceAt(above.text.lastIndex)
    val said = above.text.substring(last).trimEnd(' ', '.', '!', ':')
    return if (above.dates.any { it.range.first in last }) {
        emptyList()
    } else {
        DateLine("$said: ${value.text}").shapeMentions(context)
    }
}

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
    val told = time != null || DAY_PART.containsMatchIn(said)
    if (!told || !isTheOnlyDayAhead(date, around, context)) return null
    val thing =
        (VISIT_THING.find(said) ?: SOMEBODY_DOWN.find(said))?.takeIf {
            isTheReadersVisit(said, text.substring(around), context) &&
                !isDocumentDate(date) &&
                !speaksAgainst(around(date, time, around))
        }
    return thing?.let {
        val range = around.first + it.range.first..around.first + it.range.last
        mention(date, Cue(DateKind.Event, range, time = time?.value), range.first > date.range.first, context)
    }
}

/** Whether no other day still to come stands in the sentence [around] the date. */
private fun DateLine.isTheOnlyDayAhead(
    date: WrittenDate,
    around: IntRange,
    context: SourceContext,
): Boolean {
    val ahead =
        dates
            .filter { it.range.first in around }
            .flatMap { possibleDays(it, context.arrived, DateKind.Event).orEmpty() }
            .filter { it >= context.arrived }
            .toSet()
    return ahead.size == 1 && possibleDays(date, context.arrived, DateKind.Event)?.all { it in ahead } == true
}

/** A part of the day tells a visit's time as a clock does, though no hour comes of it. */
private val DAY_PART =
    Regex(
        """(?<![\p{L}])\p{L}{0,12}(?:vormittag|nachmittag|morgens|abends|in the (?:morning|afternoon)|""" +
            """dans la (?:matinee|apres-midi)|in mattinata|nel pomeriggio)(?![\p{L}])""",
    )

private const val CLOSING = " .!)|"
private val SMALL_LEADS = setOf("", "le", "am", "on", "um", "il", "on the")
