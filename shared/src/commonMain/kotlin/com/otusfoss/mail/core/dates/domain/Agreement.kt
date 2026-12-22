package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate

/**
 * The dates the [mentions] agree on, soonest first. A kind has one only when exactly one day fits
 * all its mentions. The quote is the first mention's, so bodies come before the subject.
 */
internal fun agreed(
    mentions: List<Mention>,
    arrived: LocalDate,
): List<MailDate> {
    val dates = mentions.earliestStay().groupBy { it.kind }.mapNotNull { (kind, said) -> date(kind, said, arrived) }
    val trialDay = dates.firstOrNull { it.kind == DateKind.TrialEnd }?.day
    return dates
        .filterNot { it.kind == DateKind.Renewal && it.day == trialDay }
        .sortedWith(compareBy<MailDate> { it.day }.thenBy { it.kind })
}

/**
 * A stay's arrival comes before its departure and a flight leaves before it lands, so of the days so
 * labelled only the earliest speaks.
 */
private fun List<Mention>.earliestStay(): List<Mention> {
    val first = filter { it.stay }.flatMap { it.days }.minOrNull()
    return filterNot { it.stay && first !in it.days }
}

private fun date(
    kind: DateKind,
    said: List<Mention>,
    arrived: LocalDate,
): MailDate? {
    val day =
        said
            .map { it.days }
            .reduce { left, right -> left intersect right }
            .singleOrNull()
            ?.takeIf { it >= arrived } ?: return null
    val times = said.mapNotNull { it.time }
    val start = times.map { it.start }.distinct().singleOrNull()
    val minutes = start?.let { times.mapNotNull { time -> time.minutes }.distinct().singleOrNull() }
    return MailDate(kind, day, time = start, minutes = minutes, source = said.first().words)
}
