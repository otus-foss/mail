package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate

/**
 * The days each of [mails] named, by kind. Mails that share a booking number of one sender count as
 * one mail here, since each says what that booking is, so a reminder of its new day repeats them all.
 */
internal class NamedTogether(
    mails: List<MessageKey>,
    speaksFor: (MessageKey) -> MailStatement,
) {
    /** Each mail's way to the one that stands for all it shares a booking with. */
    private val leads = mutableMapOf<MessageKey, MessageKey>()
    private val days: Map<MessageKey, Map<DateKind, Set<LocalDate>>>

    init {
        val first = mutableMapOf<BookingOf, MessageKey>()
        mails.forEach { mail ->
            val statement = speaksFor(mail)
            val sender = statement.sender ?: return@forEach
            statement.named
                .mapNotNull { it.bookingNumber }
                .forEach { join(mail, first.getOrPut(BookingOf(mail.loginId, sender, it)) { mail }) }
        }
        days =
            mails.groupBy(::lead).mapValues { (_, together) ->
                together
                    .flatMap { speaksFor(it).named }
                    .groupBy({ it.kind }, { it.namedDay })
                    .mapValues { it.value.toSet() }
            }
    }

    fun of(
        mail: MessageKey,
        kind: DateKind,
    ): Set<LocalDate> = days[lead(mail)]?.get(kind).orEmpty()

    private fun join(
        one: MessageKey,
        other: MessageKey,
    ) {
        val from = lead(one)
        val to = lead(other)
        if (from != to) leads[from] = to
    }

    /** Follows [leads] to the end, shortening the way as it goes, so that thousands stay quick. */
    private tailrec fun lead(mail: MessageKey): MessageKey {
        val next = leads[mail] ?: return mail
        leads[next]?.let { leads[mail] = it }
        return lead(next)
    }
}
