package com.otusfoss.mail.core.dates.domain

/**
 * The dates of a conversation's older mail that a newer mail speaks for, which then no longer count.
 * It speaks for every older date of [kinds], and of [unbookedKinds] only for those without a
 * [MailDate.booking]: by its number a later mail moves or calls off a booked date, which
 * [datesThatCount] sees to. What it takes back in words is in [withdrawals].
 */
data class SpokenFor(
    val kinds: Set<DateKind> = emptySet(),
    val unbookedKinds: Set<DateKind> = emptySet(),
    val withdrawals: Set<Withdrawal> = emptySet(),
) {
    operator fun plus(newer: SpokenFor): SpokenFor =
        SpokenFor(
            kinds = kinds + newer.kinds,
            unbookedKinds = unbookedKinds + newer.unbookedKinds,
            withdrawals = withdrawals + newer.withdrawals,
        )

    fun covers(date: MailDate): Boolean =
        date.kind in kinds ||
            (date.booking == null && date.kind in unbookedKinds) ||
            withdrawals.any { it.covers(date) }
}

/**
 * What a mail speaks for. A kind it names a date of in words, also one that is over, or one of the
 * [removed] kinds the user took its dates of, speaks for every older date of the kind. A kind it
 * books speaks for the older dates without a booking, and [withdrawals] for what they take back.
 */
fun spokenFor(
    dates: List<MailDate>,
    removed: Set<DateKind> = emptySet(),
    withdrawals: List<Withdrawal> = emptyList(),
): SpokenFor {
    val inWords = dates.filter { it.source is DateSource.Words }.map { it.kind }
    return SpokenFor(
        kinds = inWords.toSet() + removed,
        unbookedKinds = dates.filter { it.booking != null }.map { it.kind }.toSet(),
        withdrawals = withdrawals.toSet(),
    )
}
