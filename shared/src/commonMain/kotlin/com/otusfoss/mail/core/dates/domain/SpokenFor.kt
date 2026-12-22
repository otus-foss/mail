package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate

/** By kind, the days that each newer mail naming the kind gives. */
private typealias Statements = Map<DateKind, Set<Set<LocalDate>>>

/**
 * What the newer mails of a conversation say about an older one, whose dates then no longer count.
 * Every date of a [removed] kind goes. A mail that names a date of a kind speaks for the older
 * mails' dates of it: [inWords] for all of them, and [booked], from booking data, only for those
 * without a [MailDate.booking], since by its number a later mail moves or calls off a booked date,
 * which [datesThatCount] sees to. An older mail that already has one of the days a newer one gives
 * is repeated by it, not replaced, and keeps its other dates of the kind. What a mail takes back in
 * words is in [withdrawals].
 */
data class SpokenFor(
    val removed: Set<DateKind> = emptySet(),
    val inWords: Statements = emptyMap(),
    val booked: Statements = emptyMap(),
    val withdrawals: Set<Withdrawal> = emptySet(),
) {
    operator fun plus(newer: SpokenFor): SpokenFor =
        SpokenFor(
            removed = removed + newer.removed,
            inWords = inWords and newer.inWords,
            booked = booked and newer.booked,
            withdrawals = withdrawals + newer.withdrawals,
        )

    /** Whether [date], of an older mail with the dates [all], no longer counts. */
    fun covers(
        date: MailDate,
        all: List<MailDate> = listOf(date),
    ): Boolean {
        val named = all.filter { it.kind == date.kind }.map { it.namedDay }
        return date.kind in removed ||
            withdrawals.any { it.covers(date) } ||
            inWords.takes(date, named) ||
            (date.booking == null && booked.takes(date, named))
    }
}

/**
 * What a mail with [dates] speaks for. [removed] are the kinds the user took its dates of, and
 * [withdrawals] what its words take back.
 */
fun spokenFor(
    dates: List<MailDate>,
    removed: Set<DateKind> = emptySet(),
    withdrawals: List<Withdrawal> = emptyList(),
): SpokenFor {
    val days = dates.groupBy({ it.kind }, { it.namedDay }).mapValues { setOf(it.value.toSet()) }

    fun saidBy(source: (DateSource) -> Boolean): Statements {
        val kinds = dates.filter { source(it.source) }.map { it.kind }.toSet()
        return days.filterKeys { it in kinds }
    }
    return SpokenFor(
        removed = removed,
        inWords = saidBy { it is DateSource.Words },
        booked = saidBy { it == DateSource.Booking },
        withdrawals = withdrawals.toSet(),
    )
}

private infix fun Statements.and(other: Statements): Statements =
    (keys + other.keys).associateWith { get(it).orEmpty() + other[it].orEmpty() }

/**
 * Whether these take [date] from its mail, which names [named] for its kind. One that shares no day
 * with the mail replaces all of them. A day the mail shares is the newer mail's to show, unless the
 * user moved this copy of it.
 */
private fun Statements.takes(
    date: MailDate,
    named: List<LocalDate>,
): Boolean {
    val said = this[date.kind] ?: return false
    // Looked for first: a mail that replaces the date is found at once, however many there are.
    return said.any { statement -> named.none(statement::contains) } ||
        (date.found == null && said.any { date.day in it })
}
