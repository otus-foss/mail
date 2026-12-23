package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate

/**
 * What one mail of a conversation says about dates, apart from which of its own may still show. The
 * mail [named] its dates, the user [removed] kinds of them, and its words take [withdrawals] back.
 * [sender] is its verified domain, which its booking numbers belong to. [judged] tells that the date
 * model took its days for what they are, and the user left it at that.
 */
data class MailStatement(
    val named: List<MailDate> = emptyList(),
    val removed: Set<DateKind> = emptySet(),
    val withdrawals: List<Withdrawal> = emptyList(),
    val sender: String? = null,
    val judged: Boolean = false,
)

/**
 * What the newer mails of a conversation say about an older one, whose dates then no longer count,
 * gathered from the newest on. Every date of a removed kind goes. A mail that names a date of a
 * kind speaks for the older mails' dates of it: in words for all of them, and from booking data only
 * for those without a [MailDate.booking], since by its number a later mail moves or calls off a
 * booked date, which [datesThatCount] sees to. A booked date the user moved also speaks for the older
 * mails' dates of its booking number on the day it was found with. An older mail that already named
 * one of the days a newer one gives is repeated by it, not replaced, and keeps its other dates of the
 * kind. What the date model found speaks like words, but not against a date the user set.
 */
internal class NewerMails {
    private val removed = mutableSetOf<DateKind>()
    private val withdrawals = mutableSetOf<Withdrawal>()
    private val inWords = Statements()
    private val judged = Statements()
    private val booked = Statements()

    /** The days that booked dates were found with, before the user moved them. */
    private val moved = mutableSetOf<BookedDay>()

    fun add(mail: MailStatement) {
        removed += mail.removed
        withdrawals += mail.withdrawals
        mail.named.forEach { date -> date.found?.let { bookedDay(mail.sender, date, it) }?.let(moved::add) }
        mail.named.groupBy { it.kind }.forEach { (kind, dates) ->
            val days = dates.mapTo(mutableSetOf()) { it.namedDay }
            if (dates.any { it.source is DateSource.Words }) (if (mail.judged) judged else inWords).add(kind, days)
            if (dates.any { it.source == DateSource.Booking }) booked.add(kind, days)
        }
    }

    /**
     * Whether [date], of an older mail from [sender] that named the days of [ownDays] for its kind, no
     * longer counts.
     */
    fun covers(
        date: MailDate,
        sender: String?,
        ownDays: () -> Set<LocalDate>,
    ): Boolean =
        date.kind in removed ||
            withdrawals.any { it.covers(date) } ||
            inWords.takes(date, ownDays) ||
            (date.found == null && judged.takes(date, ownDays)) ||
            (date.booking == null && booked.takes(date, ownDays)) ||
            (date.found == null && bookedDay(sender, date, date.day) in moved)
}

/** A day of one [sender]'s booking [number]. */
private data class BookedDay(
    val sender: String,
    val number: String,
    val day: LocalDate,
)

/** [day] of the booking [date] is of; null without a number or a verified sender to own it. */
private fun bookedDay(
    sender: String?,
    date: MailDate,
    day: LocalDate,
): BookedDay? = date.bookingNumber?.let { number -> sender?.let { BookedDay(it, number, day) } }

/** By kind, the days that each newer mail naming the kind gives. */
private class Statements {
    private val byKind = mutableMapOf<DateKind, MutableSet<Set<LocalDate>>>()

    /** For each day of a kind, how many of those statements give it. */
    private val giving = mutableMapOf<Pair<DateKind, LocalDate>, Int>()

    fun add(
        kind: DateKind,
        days: Set<LocalDate>,
    ) {
        if (!byKind.getOrPut(kind, ::mutableSetOf).add(days)) return
        days.forEach { giving[kind to it] = (giving[kind to it] ?: 0) + 1 }
    }

    /**
     * Whether these take [date] from its mail, which named [ownDays] for its kind. A statement that
     * shares none of them replaces all of them. A day the mail shares is the newer mail's to show,
     * unless the user moved this copy of it.
     */
    fun takes(
        date: MailDate,
        ownDays: () -> Set<LocalDate>,
    ): Boolean =
        byKind[date.kind]?.anySharingNone(date.kind, ownDays()) == true ||
            (date.found == null && (date.kind to date.day) in giving)

    /** Counting settles it for most mails, however many statements there are. */
    private fun Set<Set<LocalDate>>.anySharingNone(
        kind: DateKind,
        days: Set<LocalDate>,
    ): Boolean {
        val counts = days.map { giving[kind to it] ?: 0 }
        return when {
            size > counts.sum() -> true
            size in counts -> false
            else -> any { statement -> statement.none(days::contains) }
        }
    }
}
