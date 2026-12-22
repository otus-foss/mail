package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate

/** The tickets, bookings, and appointments among the dates of [mail]. */
fun MailDates.events(mail: MessageKey): List<MailDate> = get(mail).filter { it.kind == DateKind.Event }

/** The mails with an event on one of [days]; none while the switch is off. */
internal fun MailDates.withEventOn(days: ClosedRange<LocalDate>): Set<MessageKey> =
    counted.filterValues { dates -> dates.any { it.kind == DateKind.Event && it.day in days } }.keys

/** The mails with a date of any kind on [day] or later, each with those dates; none while the switch is off. */
internal fun MailDates.datesFrom(day: LocalDate): Map<MessageKey, List<MailDate>> =
    counted
        .mapValues { (_, dates) -> dates.filter { it.day >= day } }
        .filterValues { it.isNotEmpty() }

/**
 * What the user chose about each mail's dates that can move its row. An event found in the calendar
 * or saved to it is no such choice, so looking one up does not load the list again.
 */
internal val MailDates.rowChoices: Map<MessageKey, Pair<List<MailDate>?, LocalDate?>>
    get() =
        decisions
            .filterValues { it.dates != null || it.awayUntil != null }
            .mapValues { (_, decision) -> decision.dates to decision.awayUntil }

/** The last day that [named], the dates of [mail] as found, or an earlier decision know of. */
internal fun MailDates.lastDay(
    mail: MessageKey,
    named: List<MailDate>,
): LocalDate? {
    val found = shown.records[mail]?.found?.dates
    return (named + found.orEmpty()).map { it.day }.plus(listOfNotNull(current[mail]?.until)).maxOrNull()
}
