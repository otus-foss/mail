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
