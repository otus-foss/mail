package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate

/** A date with a phrase beside it: the [days] it can mean, an event's [time], and the [words] around it. */
internal class Mention(
    val kind: DateKind,
    val days: Set<LocalDate>,
    val time: EventTime?,
    val words: DateSource.Words,
)

/** What a source's sentences are judged with: its subject, and whether it speaks of a subscription. */
internal class SourceContext(
    val arrived: LocalDate,
    val subject: String,
    val renews: Boolean,
)

/** The mentions on each line, and of a date set alone under its label, as table cells come out. */
internal fun mentions(
    lines: List<DateLine>,
    context: SourceContext,
): List<Mention> = lines.indices.flatMap { lines[it].mentions(context) + labeled(lines, it, context) }

private fun DateLine.mentions(context: SourceContext): List<Mention> {
    if (dates.isEmpty()) return emptyList()
    val before = cuesBefore()
    val after = cuesAfter()
    return dates.indices
        .filterNot(::crowded)
        .flatMap { mentionsOf(it, before, after, context) }
}

internal fun DateLine.cuesBefore(): List<Cue> =
    (dueCues() + renewalCues() + trialCues() + eventCues()).sortedBy { it.range.first }

private fun DateLine.cuesAfter(): List<Cue> = dueAfterCues() + renewalAfterCues() + trialAfterCues()

/** Whether another date follows or leads the one at [index] directly, as columns of a table do. */
internal fun DateLine.crowded(index: Int): Boolean =
    listOf(index - 1, index).any { first ->
        val from =
            dates
                .getOrNull(first)
                ?.range
                ?.last
                ?.plus(1) ?: return@any false
        val until = dates.getOrNull(first + 1)?.range?.first ?: return@any false
        until - from <= LONGEST_LINK && BETWEEN_DATES.matches(folded.substring(from, until))
    }

/** One mention for each kind the phrases beside the date at [index] give it. */
internal fun DateLine.mentionsOf(
    index: Int,
    before: List<Cue>,
    after: List<Cue>,
    context: SourceContext,
): List<Mention> {
    val date = dates[index]
    val found =
        before.filter { reaches(it, date) }.map { it to false } +
            after.filter { reachesBack(it, index) }.map { it to true }
    return found
        .groupBy { it.first.kind }
        .values
        .mapNotNull { cues -> cues.firstNotNullOfOrNull { (cue, follows) -> mention(date, cue, follows, context) } }
}

private fun DateLine.reaches(
    cue: Cue,
    date: WrittenDate,
): Boolean =
    cue.range.last < date.range.first &&
        leadsTo(cue.range.last + 1, date.range.first, cue.kind) &&
        cue.follows?.matchesAt(folded, date.range.last + 1) != false &&
        !(cue.amount && date.readings.any { it.year == null })

/** Whether the phrase after the date at [index] speaks of that date. */
private fun DateLine.reachesBack(
    cue: Cue,
    index: Int,
): Boolean {
    val date = dates[index]
    val from = date.range.last + 1
    val near = cue.range.first in from..from + LONGEST_WAY_BACK
    if (!near || dates.getOrNull(index + 1)?.let { it.range.first < cue.range.first } == true) return false
    val head = folded.substring(maxOf(0, date.range.first - WORD_BEFORE), date.range.first)
    return folded.substring(from, cue.range.first).split(' ').count { it.isNotEmpty() } <= MOST_WORDS_BACK &&
        sentence(date.range.first..date.range.last).last >= cue.range.last &&
        dates.none { it.range.first > cue.range.last && leadsTo(cue.range.last + 1, it.range.first, cue.kind) } &&
        !DOCUMENT_DATE.containsMatchIn(head) &&
        !(cue.kind == DateKind.Renewal && RUNS_UNTIL.containsMatchIn(head))
}

private fun DateLine.mention(
    date: WrittenDate,
    cue: Cue,
    follows: Boolean,
    context: SourceContext,
): Mention? {
    val around = minOf(cue.range.first, date.range.first)..maxOf(cue.range.last, date.range.last)
    val possible = possibleDays(date, context.arrived, cue.kind)
    val days = possible?.takeIf { allows(cue, sentenceText(around), context) } ?: return null
    val time = if (cue.kind == DateKind.Event) timeAfter(date.range.last) else null
    val words = quote(cue.range, date.range, time?.end ?: (date.range.last + 1), follows)
    return Mention(cue.kind, days, time, words)
}

private const val LONGEST_LINK = 10
private const val MOST_WORDS_BACK = 12
private const val LONGEST_WAY_BACK = 150
private const val WORD_BEFORE = 10

private val BETWEEN_DATES = Regex("""(?:[ ,/&+|-]|(?:and|or|to|bis|und|oder|au|a|e|o|al) )*""")

/** Words before a date that make it a document's own: "die Rechnung vom 15.01. ist fällig". */
private val DOCUMENT_DATE = Regex("""(?<![\p{L}])(?:vom|von|of|from|dated|du|del|dal|seit|since) $""")

/** "bis 29.01. verlängert" runs until then, and does not renew then. */
private val RUNS_UNTIL = wholeWords(listOf("bis(?: zum)?", "until", "through", "jusqu'au", "fino al"))
