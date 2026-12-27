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
    val dates = mentions.onlyEarliest().groupBy { it.kind }.mapNotNull { (kind, said) -> date(kind, said, arrived) }
    val trialDay = dates.firstOrNull { it.kind == DateKind.TrialEnd }?.day
    return dates
        .filterNot { it.kind == DateKind.Renewal && it.day == trialDay }
        .sortedWith(compareBy<MailDate> { it.day }.thenBy { it.kind })
}

/**
 * A stay's arrival comes before its departure, a flight leaves before it lands and the first book is
 * due first, so of the days so marked only the earliest speaks.
 */
private fun List<Mention>.onlyEarliest(): List<Mention> {
    val first =
        filter { it.earliest }
            .groupBy { it.kind }
            .mapValues { (_, said) -> said.flatMap { it.days }.minOrNull() }
    return filterNot { it.earliest && first[it.kind] !in it.days }
}

/** A trip that arrives the day it leaves starts when it leaves, which the arrival never says for it. */
private fun List<Mention>.times(): List<EventTime> = filter { it.leaves }.ifEmpty { this }.mapNotNull { it.time }

/** The day the mail arrived is when a visit was booked, unless a time on it says when to come. */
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
    val times = said.times()
    val start = times.map { it.start }.distinct().singleOrNull()
    val minutes = start?.let { times.mapNotNull { time -> time.minutes }.distinct().singleOrNull() }
    val booked = kind == DateKind.Event && day == arrived && start == null
    return MailDate(kind, day, time = start, minutes = minutes, source = said.first().words).takeUnless { booked }
}
