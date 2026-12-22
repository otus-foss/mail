package com.otusfoss.mail.core.dates.domain

/** A date on the next line belongs to a label only when nothing else could claim it. */
internal fun labeled(
    lines: List<DateLine>,
    index: Int,
    context: SourceContext,
): List<Mention> =
    lines
        .getOrNull(index + 1)
        ?.takeIf { it.isLoneDate() && lines.getOrNull(index + 2)?.isLoneDate() != true }
        ?.let { labelOverDate(lines[index], it, context) }
        .orEmpty()

private fun labelOverDate(
    label: DateLine,
    value: DateLine,
    context: SourceContext,
): List<Mention> {
    val joined = DateLine("${label.text} ${value.text}")
    val last = joined.dates.lastIndex
    val before = joined.cuesBefore().filter { it.range.last < label.text.length } + label.headingCues()
    return if (last < 0 || joined.crowded(last)) emptyList() else joined.mentionsOf(last, before, emptyList(), context)
}

private fun DateLine.isLoneDate(): Boolean {
    val date = dates.singleOrNull() ?: return false
    val end = timeAfter(date.range.last)?.end ?: (date.range.last + 1)
    return (text.substring(0, date.range.first) + text.substring(end)).all { it in AROUND_A_DATE }
}

private const val AROUND_A_DATE = " .,;|*-"
