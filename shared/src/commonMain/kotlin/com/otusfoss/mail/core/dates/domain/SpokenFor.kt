package com.otusfoss.mail.core.dates.domain

/**
 * The dates of a conversation's older mail that a newer mail speaks for, which then no longer count.
 * It speaks for every older date of [kinds], and of [unbookedKinds] only for those without a
 * [MailDate.booking]: by its number a later mail moves or calls off a booked date, which
 * [datesThatCount] sees to.
 */
data class SpokenFor(
    val kinds: Set<DateKind> = emptySet(),
    val unbookedKinds: Set<DateKind> = emptySet(),
) {
    operator fun plus(newer: SpokenFor): SpokenFor = SpokenFor(kinds + newer.kinds, unbookedKinds + newer.unbookedKinds)

    fun covers(date: MailDate): Boolean = date.kind in kinds || (date.booking == null && date.kind in unbookedKinds)
}

/**
 * What a mail speaks for. A kind it names a date of in words, also one that is over, or one of the
 * [removed] kinds the user took its dates of, speaks for every older date of the kind. A kind it
 * books speaks for the older dates without a booking.
 */
fun spokenFor(
    dates: List<MailDate>,
    removed: Set<DateKind> = emptySet(),
): SpokenFor =
    SpokenFor(
        kinds = dates.filter { it.source is DateSource.Words }.map { it.kind }.toSet() + removed,
        unbookedKinds = dates.filter { it.booking != null }.map { it.kind }.toSet(),
    )
