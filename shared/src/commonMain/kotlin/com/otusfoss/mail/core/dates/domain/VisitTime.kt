package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wordsBefore

/** A visit's time and where it starts on its line, which may be before the date. */
internal class VisitTime(
    val value: EventTime,
    val from: Int,
)

/** The time behind the date, or right before it, or the only one the sentence names with "at". */
internal fun DateLine.timeBeside(
    date: WrittenDate,
    around: IntRange,
): VisitTime? {
    val after = timeAfter(date.range.last)
    if (after != null) return VisitTime(after, date.range.last + 1)
    val times =
        (around.first..minOf(around.last, text.lastIndex))
            .filter { at -> folded[at].isDigit() && folded.getOrNull(at - 1)?.isDigit() != true }
            .filter { at -> dates.none { at in it.range } }
            .mapNotNull { at -> timeAfter(at - 1)?.let { VisitTime(it, at) } }
    val before = times.firstOrNull { it.value.end <= date.range.first && leadsToTheDate(it, date) }
    return before ?: times.singleOrNullByStart()?.takeIf { saysAt(it) }
}

/** "at 10:40 on Thursday", "um 14 Uhr am 3. März". */
private fun DateLine.leadsToTheDate(
    time: VisitTime,
    date: WrittenDate,
): Boolean = TIME_THEN_DATE.matches(folded.substring(time.value.end, date.range.first))

/** A range is found once at its start and once at its end, which is one time. */
private fun List<VisitTime>.singleOrNullByStart(): VisitTime? =
    firstOrNull()?.takeIf { first -> all { it.from < first.value.end } }

private fun DateLine.saysAt(time: VisitTime): Boolean = AT.containsMatchIn(folded.wordsBefore(time.from, LEAD_WIDTH))

private const val LEAD_WIDTH = 10
private val TIME_THEN_DATE = Regex(""",? ?(?:uhr )?(?:on|am|le|il|den|on the)?,? ?\(?""")
private val AT = Regex("""(?<![\p{L}])(?:at|um|a|alle|ore|between|zwischen|entre|tra|fra) $""")
