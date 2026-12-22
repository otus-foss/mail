package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate

/**
 * What one mail of a conversation says about dates, apart from which of its own may still show. The
 * mail [named] its dates, the user [removed] kinds of them, and its words take [withdrawals] back.
 */
data class MailStatement(
    val named: List<MailDate> = emptyList(),
    val removed: Set<DateKind> = emptySet(),
    val withdrawals: List<Withdrawal> = emptyList(),
)

/**
 * What the newer mails of a conversation say about an older one, whose dates then no longer count,
 * gathered from the newest on. Every date of a removed kind goes. A mail that names a date of a
 * kind speaks for the older mails' dates of it: in words for all of them, and from booking data only
 * for those without a [MailDate.booking], since by its number a later mail moves or calls off a
 * booked date, which [datesThatCount] sees to. An older mail that already named one of the days a
 * newer one gives is repeated by it, not replaced, and keeps its other dates of the kind.
 */
internal class NewerMails {
    private val removed = mutableSetOf<DateKind>()
    private val withdrawals = mutableSetOf<Withdrawal>()
    private val inWords = Statements()
    private val booked = Statements()

    fun add(mail: MailStatement) {
        removed += mail.removed
        withdrawals += mail.withdrawals
        mail.named.groupBy { it.kind }.forEach { (kind, dates) ->
            val days = dates.mapTo(mutableSetOf()) { it.namedDay }
            if (dates.any { it.source is DateSource.Words }) inWords.add(kind, days)
            if (dates.any { it.source == DateSource.Booking }) booked.add(kind, days)
        }
    }

    /** Whether [date], of an older mail that named the days of [ownDays] for its kind, no longer counts. */
    fun covers(
        date: MailDate,
        ownDays: () -> Set<LocalDate>,
    ): Boolean =
        date.kind in removed ||
            withdrawals.any { it.covers(date) } ||
            inWords.takes(date, ownDays) ||
            (date.booking == null && booked.takes(date, ownDays))
}

/** By kind, the days that each newer mail naming the kind gives, and all of those days together. */
private class Statements {
    private val byMail = mutableMapOf<DateKind, MutableSet<Set<LocalDate>>>()
    private val together = mutableMapOf<DateKind, MutableSet<LocalDate>>()

    fun add(
        kind: DateKind,
        days: Set<LocalDate>,
    ) {
        byMail.getOrPut(kind, ::mutableSetOf) += days
        together.getOrPut(kind, ::mutableSetOf) += days
    }

    /**
     * Whether these take [date] from its mail, which named [ownDays] for its kind. A statement that
     * shares none of them replaces all of them. A day the mail shares is the newer mail's to show,
     * unless the user moved this copy of it.
     */
    fun takes(
        date: MailDate,
        ownDays: () -> Set<LocalDate>,
    ): Boolean {
        val said = byMail[date.kind] ?: return false
        val own = ownDays()
        // Looked for first: a mail that replaces the date is found at once, however many there are.
        return said.any { days -> days.none(own::contains) } ||
            (date.found == null && date.day in together[date.kind].orEmpty())
    }
}
