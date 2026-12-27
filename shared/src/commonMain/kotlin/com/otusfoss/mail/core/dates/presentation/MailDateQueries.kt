package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.SavedDate
import com.otusfoss.mail.core.dates.domain.Withdrawal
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
 * The days that mail which arrived after one of [mails] names, past ones too: a newer day of a
 * conversation replaces a coming one, also once it is over.
 */
internal fun MailDates.namedSince(mails: Set<MessageKey>): Map<MessageKey, List<MailDate>> {
    val oldest = mails.mapNotNull { shown.records[it]?.arrived }.minOrNull() ?: return emptyMap()
    return shown.records
        .filterValues { it.arrived > oldest && it.found.dates.isNotEmpty() }
        .mapValues { it.value.found.dates }
}

/** What each mail takes back from the older mail of its conversation, for those that do. */
internal val MailDates.withdrawing: Map<MessageKey, List<Withdrawal>>
    get() = shown.records.mapValues { it.value.found.withdrawals }.filterValues { it.isNotEmpty() }

/**
 * What the user chose about each mail's dates that can move its row. An event found in the calendar
 * or saved to it is no such choice, so looking one up does not load the list again.
 */
internal val MailDates.rowChoices: Map<MessageKey, Pair<List<MailDate>?, LocalDate?>>
    get() =
        decisions
            .filterValues { it.dates != null || it.awayUntil != null }
            .mapValues { (_, decision) -> decision.dates to decision.awayUntil }

/** The last day that [named], the dates of [mail] as found, or the decision [before] know of. */
internal fun MailDates.lastDay(
    mail: MessageKey,
    named: List<MailDate>,
    before: DateDecision?,
): LocalDate? {
    val found = shown.records[mail]?.found?.dates
    return (named + found.orEmpty()).map { it.day }.plus(listOfNotNull(before?.until)).maxOrNull()
}

/**
 * Whether this device added the event of [mail]'s calendar file, so that the card may take it out
 * again. A mail that gives no date from its file has no record to ask, and counts as added.
 */
fun MailDates.addedFile(mail: MessageKey): Boolean {
    val uids = get(mail).mapNotNull { it.uid }
    return uids.isEmpty() ||
        uids.any { added(mail.loginId, shown.records[mail]?.sender, it) } ||
        decisions[mail]?.events.orEmpty().any { it.written }
}

/**
 * Whether this device added the event of a file's [uid], from any mail of the login and [sender].
 * Everyone who got the file knows its uid, so another sender's mail may not write over that event.
 */
internal fun MailDates.added(
    loginId: String,
    sender: String?,
    uid: String?,
): Boolean = uid != null && written(loginId, sender).any { it.uid == uid }

/** The events this device added from mail of the login and [sender]. */
internal fun MailDates.written(
    loginId: String,
    sender: String?,
): List<SavedDate> =
    decisions
        .filterKeys { it.loginId == loginId && shown.records[it]?.sender == sender }
        .values
        .flatMap { it.events }
        .filter { it.written }
