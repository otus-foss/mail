package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.inJunk
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate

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
 * The date a conversation names on [today]: that of the newest of its mails that counts and has a
 * date still coming that no newer one speaks for, since older mail often names what a newer one
 * changed. [newestFirst] pairs each mail with its mailboxes, [speaksFor] says what a mail says, and
 * [datesOf] gives those of its dates that may show, which a caller can narrow without changing what
 * the mail said. A mail that does not count speaks for nothing.
 */
fun conversationDate(
    newestFirst: List<Pair<MessageKey, Set<String>>>,
    folders: Map<String, MessageFolder>,
    today: LocalDate,
    speaksFor: (MessageKey) -> MailStatement,
    datesOf: (MessageKey) -> List<MailDate>,
): DatedMail? {
    val statements = mutableMapOf<MessageKey, MailStatement>()
    val statement = { mail: MessageKey -> statements.getOrPut(mail) { speaksFor(mail) } }
    val mails = newestFirst.filter { countsForDates(it.second, folders) }.map { it.first }
    // Read only once a newer mail has said something that an older date has to be held against.
    val named by lazy { NamedTogether(mails, statement) }
    val newer = NewerMails()
    for (mail in mails) {
        val date =
            datesOf(mail)
                .filterNot { shown -> newer.covers(shown, statement(mail).sender) { named.of(mail, shown.kind) } }
                .counting(today)
        if (date != null) return DatedMail(mail, date)
        newer.add(statement(mail))
    }
    return null
}

/** Which kind counts first on one day at one time. */
private val KIND_ORDER = listOf(DateKind.Due, DateKind.TrialEnd, DateKind.Renewal, DateKind.Event)

private val COUNTING_ORDER = compareBy<MailDate>({ it.day }, { it.time }, { KIND_ORDER.indexOf(it.kind) })
