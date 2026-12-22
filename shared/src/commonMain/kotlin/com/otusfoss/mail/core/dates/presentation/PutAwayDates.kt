package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.threadMails
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** What put a ticket away, each with a day of its own, so that taking one back leaves the other. */
internal enum class AwayBy {
    Filing,
    ReadLater,
    ;

    fun day(decision: DateDecision): LocalDate? = if (this == Filing) decision.putAway else decision.savedForLater

    fun set(
        decision: DateDecision,
        day: LocalDate?,
    ): DateDecision = if (this == Filing) decision.copy(putAway = day) else decision.copy(savedForLater = day)
}

/**
 * Puts the tickets of [mails], by default every mail of [message]'s conversation, away: those of
 * [today] and tomorrow that hold its row on top, so that neither brings it back. A later day, such
 * as the return leg of a trip, comes up on its own day before. Calling the result takes that back.
 */
internal fun MailDates.putAwayTickets(
    message: MailMessage,
    today: LocalDate,
    mails: List<MessageKey> = message.threadMails,
    by: AwayBy = AwayBy.Filing,
): () -> Unit {
    val days = today..today.plus(1, DateTimeUnit.DAY)
    val events = mails.associateWith(::events).filterValues { it.isNotEmpty() }
    val last =
        events.values
            .flatten()
            .map { it.day }
            .filter { it in days }
            .maxOrNull() ?: message.placedBy?.at?.date
    return last?.let { putAway(events.keys, it, by) } ?: {}
}

/** Those of [mails] that a save to Read later put away. */
internal fun MailDates.savedForLater(mails: Collection<MessageKey>): List<MessageKey> =
    current.let { saved -> mails.filter { saved[it]?.savedForLater != null } }

/** Ends what a save to Read later put away of [mails]. */
internal fun MailDates.takeFromReadLater(mails: Collection<MessageKey>) {
    val saved = current
    write(mails.mapNotNull { mail -> saved[mail]?.let { mail to it.copy(savedForLater = null) } }.toMap())
}

/** Puts each of [mails] away up to [day]. Calling the result takes that back, and nothing else. */
private fun MailDates.putAway(
    mails: Collection<MessageKey>,
    day: LocalDate,
    by: AwayBy,
): () -> Unit {
    val saved = current
    val before = mails.associateWith { saved[it] }
    val removed = mails.associateWith { removals[it.loginId] }
    write(
        before.mapValues { (_, had) ->
            by.set(had?.copy(until = maxOf(had.until, day)) ?: DateDecision(null, day), day)
        },
    )
    return {
        val now = current
        write(
            before.entries
                .mapNotNull { (mail, had) ->
                    now[mail]
                        ?.takeIf { by.day(it) == day && removals[mail.loginId] == removed[mail] }
                        ?.let { mail to by.set(it, had?.let(by::day)) }
                }.toMap(),
        )
    }
}
