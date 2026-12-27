package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate

/**
 * The time a label puts right under a day, for each day so written. "Date", the day, "Heure",
 * "15h00" says when, also where another rule found the day and the rows name no gathering. So does
 * the line right below a day's line, a start's label or a clock alone, when the day has one such time.
 */
internal fun timesUnderDays(
    lines: List<DateLine>,
    context: SourceContext,
): Map<Set<LocalDate>, EventTime> = lines.timesBelow(context) + lines.labelledTimes(context)

private fun List<DateLine>.labelledTimes(context: SourceContext): Map<Set<LocalDate>, EventTime> {
    val journey = tellOfAJourney(context)
    return indices
        .flatMap { daysAt(it) + daysAt(it, BlockWords.departingLabel) }
        .mapNotNull { day ->
            val hour =
                (day.at + 1..minOf(day.at + 2, lastIndex))
                    .flatMap { hoursAt(it, journey) }
                    .firstOrNull { it.rank >= Rank.Time }
            possibleDays(day.date, context.arrived, DateKind.Event)?.let { days -> hour?.let { days to it.time } }
        }.toMap()
}

private fun List<DateLine>.timesBelow(context: SourceContext): Map<Set<LocalDate>, EventTime> =
    zipWithNext()
        .mapNotNull { (line, below) ->
            val date = line.dates.singleOrNull() ?: return@mapNotNull null
            val time = below.onlyTime() ?: below.namedStart() ?: return@mapNotNull null
            // A receipt prints the day it arrives over a clock, which makes no visit of it.
            possibleDays(date, context.arrived, DateKind.Event)
                ?.takeIf { context.arrived !in it }
                ?.let { it to time.value }
        }.groupBy({ it.first }, { it.second })
        .mapNotNull { (days, times) -> times.distinctBy { it.start }.singleOrNull()?.let { days to it } }
        .toMap()
