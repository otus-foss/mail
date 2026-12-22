package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.threadMails
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * Puts the tickets of [mails], by default every mail of [message]'s conversation, away: those of
 * [today] and tomorrow that hold its row on top, so that neither brings it back. A later day, such
 * as the return leg of a trip, comes up on its own day before. Calling the result takes that back.
 */
internal fun MailDates.putAwayTickets(
    message: MailMessage,
    today: LocalDate,
    mails: List<MessageKey> = message.threadMails,
): () -> Unit {
    val days = today..today.plus(1, DateTimeUnit.DAY)
    val events = mails.associateWith(::events).filterValues { it.isNotEmpty() }
    val last =
        events.values
            .flatten()
            .map { it.day }
            .filter { it in days }
            .maxOrNull() ?: message.placedBy?.at?.date
    return last?.let { putAway(events.keys, it) } ?: {}
}

/** Puts each of [mails] away up to [day]. Calling the result takes that back, and nothing else. */
private fun MailDates.putAway(
    mails: Collection<MessageKey>,
    day: LocalDate,
): () -> Unit {
    val saved = current
    val before = mails.associateWith { saved[it] }
    val removed = mails.associateWith { removals[it.loginId] }
    write(
        before.mapValues { (_, had) ->
            had?.copy(until = maxOf(had.until, day), putAway = day) ?: DateDecision(null, day, day)
        },
    )
    return {
        val now = current
        write(
            before.entries
                .mapNotNull { (mail, had) ->
                    now[mail]
                        ?.takeIf { it.putAway == day && removals[mail.loginId] == removed[mail] }
                        ?.let { mail to it.copy(putAway = had?.putAway) }
                }.toMap(),
        )
    }
}
