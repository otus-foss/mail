package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * Each mail's dates that count: the user's decision for it, else what the finder read without what a
 * later mail took back. A mail with none is left out.
 *
 * Only mail of the same login, from the same verified domain, that arrived later takes a date back,
 * and only one with a [MailDate.booking]. It does so by giving that booking a date the earlier mail
 * does not have, or by calling it off. A date the later mail repeats stays. The work grows with the
 * number of records and not with its square, since one sender can send thousands.
 */
fun datesThatCount(
    records: Map<MessageKey, DateRecord>,
    decisions: Map<MessageKey, DateDecision>,
): Map<MessageKey, List<MailDate>> {
    val takenBack = takenBack(records)
    val found =
        records.mapValues { (mail, record) ->
            record.found.dates.filterNot { date ->
                date.bookings.any { TakenBack(mail, it, date.slot) in takenBack }
            }
        }
    val decided = decisions.mapNotNull { (mail, decision) -> decision.dates?.let { mail to it } }
    return (found + decided).filterValues { it.isNotEmpty() }
}

/** A booking as one sender names it to one login. */
internal data class BookingOf(
    val loginId: String,
    val sender: String,
    val booking: String,
)

/** The day and time that make a date of a booking the same date in two mails. */
private data class Slot(
    val day: LocalDate,
    val time: LocalTime?,
)

private val MailDate.slot: Slot get() = Slot(day, time)

/** What a later mail can name this date by: its booking number, and the uid of its calendar file. */
private val MailDate.bookings: List<String> get() = listOfNotNull(booking, uid?.let(::fileBooking)).distinct()

/** A date a later mail took back from [mail]. */
private data class TakenBack(
    val mail: MessageKey,
    val booking: String,
    val slot: Slot,
)

/** What one mail says of one booking: the dates it gives, and the days it calls off, null for no day. */
private class BookingMention(
    val mail: MessageKey,
    val arrived: Long,
    val slots: Set<Slot>,
    val calledOff: Set<LocalDate?>,
)

private fun takenBack(records: Map<MessageKey, DateRecord>): Set<TakenBack> =
    records.entries
        .asSequence()
        .flatMap { (mail, record) -> record.bookingMentions(mail) }
        .groupBy({ it.first }, { it.second })
        .flatMap { (of, mentions) -> mentions.takenBack(of.booking) }
        .toSet()

private fun DateRecord.bookingMentions(mail: MessageKey): List<Pair<BookingOf, BookingMention>> {
    val domain = sender ?: return emptyList()
    val given =
        found.dates
            .flatMap { date ->
                date.bookings.map { it to date.slot }
            }.groupBy({ it.first }, { it.second })
    val calledOff = found.calledOff.groupBy({ it.booking }, { it.day })
    return (given.keys + calledOff.keys).map { booking ->
        val mention =
            BookingMention(mail, arrived, given[booking].orEmpty().toSet(), calledOff[booking].orEmpty().toSet())
        BookingOf(mail.loginId, domain, booking) to mention
    }
}

/** Goes from the newest mail to the oldest, asking of each what those that arrived later take back. */
private fun List<BookingMention>.takenBack(booking: String): List<TakenBack> {
    val later = LaterMail()
    val newestFirst = groupBy { it.arrived }.entries.sortedByDescending { it.key }
    return buildList {
        // Mails that arrived at the same moment take nothing from each other.
        for ((_, together) in newestFirst) {
            together.forEach { mention ->
                later.takes(mention).forEach { add(TakenBack(mention.mail, booking, it)) }
            }
            together.forEach(later::add)
        }
    }
}

/** What the mails that arrived after the one asked about say of a booking. */
private class LaterMail {
    private val given = Sightings<Slot>()
    private val calledOff = Sightings<LocalDate?>()

    fun add(mention: BookingMention) {
        given.add(mention.slots, mention.slots)
        calledOff.add(mention.calledOff, mention.slots)
    }

    /** The dates of [mention] that a later mail, which did not repeat them, moved or called off. */
    fun takes(mention: BookingMention): List<Slot> {
        val days = mention.slots.mapTo(mutableSetOf<LocalDate?>()) { it.day }
        return mention.slots.filter { slot ->
            // Moved: a later mail gave a date this mail does not have. Called off: a later mail named
            // this date's day, no day, or a day none of this mail's dates is on.
            given.without(slot, except = mention.slots) || calledOff.without(slot, except = days - slot.day)
        }
    }
}

/**
 * The things later mails named and, for each, the dates that every mail naming it repeats. It tells
 * whether some mail named a thing without repeating a date, in time that does not grow with the
 * number of mails.
 */
private class Sightings<T> {
    private val alwaysWith = mutableMapOf<T, Set<Slot>>()

    /** For each date, how many things every mail naming them gave it with. */
    private val alwaysCount = mutableMapOf<Slot, Int>()

    fun add(
        things: Set<T>,
        repeated: Set<Slot>,
    ) = things.forEach { thing ->
        val before = alwaysWith[thing]
        val after = before?.intersect(repeated) ?: repeated
        alwaysWith[thing] = after
        if (before == null) count(after, by = 1) else count(before - after, by = -1)
    }

    /** Whether a mail named a thing outside [except] and did not repeat [slot]. */
    fun without(
        slot: Slot,
        except: Set<T>,
    ): Boolean {
        val named = alwaysWith.size - (alwaysCount[slot] ?: 0)
        return named > except.count { thing -> alwaysWith[thing]?.contains(slot) == false }
    }

    private fun count(
        slots: Set<Slot>,
        by: Int,
    ) = slots.forEach { alwaysCount[it] = (alwaysCount[it] ?: 0) + by }
}
