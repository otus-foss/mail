package com.otusfoss.mail.core.dates.domain

/**
 * A sentence with a date, cut where the rules look: [all] of it, the [head] before the date and its
 * time, the [lead] right before the date, and the [tail] after both. All folded.
 */
internal class AroundDate(
    val all: String,
    val head: String,
    val lead: String,
    val tail: String,
) {
    /** The tail up to where another clause starts. */
    val rest: String get() = tail.split(CLAUSE_EDGE, limit = 2).first()
}

private val CLAUSE_EDGE = Regex("""[,;(]| [-–|] | (?:and|und|et|e) """)

internal fun DateLine.around(
    date: WrittenDate,
    time: VisitTime?,
    around: IntRange,
): AroundDate {
    val start = minOf(date.range.first, time?.from ?: date.range.first).coerceAtLeast(around.first)
    val end = maxOf(date.range.last + 1, time?.value?.end ?: 0).coerceAtMost(around.last + 1)
    return AroundDate(
        all = folded.substring(around),
        head = folded.substring(around.first, start),
        lead = folded.substring(around.first, date.range.first.coerceAtLeast(around.first)),
        tail = folded.substring(end, around.last + 1),
    )
}
