package com.otusfoss.mail.core.dates.domain

/**
 * What the user reads as the reason for a date: from the start of the sentence when that is short,
 * else from the phrase at [cue], up to the end of the date and its time at [end]. A phrase that
 * [follows] its date ends the quote instead.
 */
internal fun DateLine.quote(
    cue: IntRange,
    date: IntRange,
    end: Int,
    follows: Boolean,
): DateSource.Words {
    val sentence = sentence(minOf(cue.first, date.first)..maxOf(cue.last, end - 1))
    val opening = (sentence.first..date.first).firstOrNull { text[it] != ' ' } ?: date.first
    val start = if (follows) minOf(opening, date.first) else minOf(opening, cue.first)
    val stop = if (follows) cue.last + 1 else end
    val from =
        when {
            stop - start <= SHORT_SENTENCE -> start
            follows -> date.first
            else -> cue.first
        }
    val cut = if (stop - from <= LONGEST) stop else text.lastIndexOf(' ', from + LONGEST).coerceAtLeast(end)
    return DateSource.Words(text.substring(from, cut), date.first - from, end - from)
}

private const val SHORT_SENTENCE = 80
private const val LONGEST = 120
