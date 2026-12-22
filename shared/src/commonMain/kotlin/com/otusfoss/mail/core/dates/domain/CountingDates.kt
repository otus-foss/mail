package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.inJunk
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate

/** A date that counts, and the mail it is in, which every action on the date works on. */
data class DatedMail(
    val mail: MessageKey,
    val date: MailDate,
)

/**
 * The date that counts among these on [today]: the first that is not over, today included, by the day
 * the mail prints. On one day a date without a time comes first, then the times in order, and a
 * trial's end before a renewal.
 */
fun List<MailDate>.counting(today: LocalDate): MailDate? = filter { it.day >= today }.minWithOrNull(COUNTING_ORDER)

/**
 * Whether the dates of a mail in [mailboxIds] count: one of its mailboxes is in [folders] and does not
 * stay quiet. Mail that is also in Spam counts as spam, as it does for parcels.
 */
fun countsForDates(
    mailboxIds: Set<String>,
    folders: Map<String, MessageFolder>,
): Boolean = !inJunk(mailboxIds, folders) && mailboxIds.mapNotNull(folders::get).any { it.role?.staysQuiet != true }

/**
 * The date a conversation names on [today]: that of the newest of its mails that counts and has a date
 * still coming, since older mail often repeats what a newer one changed. [newestFirst] pairs each mail
 * with its mailboxes, and [datesOf] gives its dates.
 */
fun conversationDate(
    newestFirst: List<Pair<MessageKey, Set<String>>>,
    folders: Map<String, MessageFolder>,
    today: LocalDate,
    datesOf: (MessageKey) -> List<MailDate>,
): DatedMail? =
    newestFirst
        .asSequence()
        .filter { (_, mailboxIds) -> countsForDates(mailboxIds, folders) }
        .firstNotNullOfOrNull { (mail, _) -> datesOf(mail).counting(today)?.let { DatedMail(mail, it) } }

private val COUNTING_ORDER = compareBy<MailDate>({ it.day }, { it.time }, { it.kind.sameDayRank })

private val DateKind.sameDayRank: Int
    get() =
        when (this) {
            DateKind.Due -> 0
            DateKind.TrialEnd -> 1
            DateKind.Renewal -> 2
            DateKind.Event -> 3
        }
