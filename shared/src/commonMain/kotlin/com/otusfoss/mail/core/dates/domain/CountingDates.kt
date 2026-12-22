package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * The date that counts among these on [today]: the first that is not over, today included, by the day
 * the mail prints. On one day a date without a time comes first, then the times in order, and a
 * trial's end before a renewal.
 */
fun List<MailDate>.counting(today: LocalDate): MailDate? = filter { it.day >= today }.minWithOrNull(COUNTING_ORDER)

/**
 * Whether the dates of a mail in [mailboxIds] count: one of its mailboxes is in [folders] and does not
 * stay quiet. Mail that is also in Spam counts as spam, as it does for parcels. A folder below Trash
 * or Spam counts as that.
 */
fun countsForDates(
    mailboxIds: Set<String>,
    folders: Map<String, MessageFolder>,
): Boolean {
    val roles = mailboxIds.mapNotNull(folders::get).map { it.countsAs }
    return MailboxRole.Junk !in roles && roles.any { it?.staysQuiet != true }
}

/**
 * The date a conversation names on [today]: that of the newest of its mails that counts and has a
 * date still coming that no newer one speaks for, since older mail often names what a newer one
 * changed. An event today or tomorrow comes before a deadline on a later day, whichever of the mails
 * holds it, unless a newer one speaks for it. [newestFirst] pairs each mail with its mailboxes,
 * [speaksFor] says what a mail says, and [datesOf] gives those of its dates that may show, which a
 * caller can narrow without changing what the mail said. A mail that does not count speaks for
 * nothing.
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
    // Newest first, each mail with those of its dates that no newer one speaks for.
    val walk =
        mails
            .asSequence()
            .map { mail ->
                val open =
                    datesOf(mail).filterNot { shown ->
                        newer.covers(shown, statement(mail).sender) { named.of(mail, shown.kind) }
                    }
                newer.add(statement(mail))
                mail to open
            }.iterator()
    val first =
        walk
            .asSequence()
            .firstNotNullOfOrNull { (mail, open) -> open.counting(today)?.let { DatedMail(mail, it) } }
    // The walk goes on from there, over the older mails.
    return first?.let { walk.asSequence().eventBefore(it.date, today) ?: it }
}

/**
 * The soonest event today or tomorrow among these mails' dates that is on a day before that of
 * [deadline]; null when there is none, or [deadline] is no deadline.
 */
private fun Sequence<Pair<MessageKey, List<MailDate>>>.eventBefore(
    deadline: MailDate,
    today: LocalDate,
): DatedMail? {
    if (!deadline.kind.isDeadline) return null
    val days = today..minOf(today.plus(1, DateTimeUnit.DAY), deadline.day.minus(1, DateTimeUnit.DAY))
    return flatMap { (mail, open) ->
        open.filter { it.kind == DateKind.Event && it.day in days }.map { DatedMail(mail, it) }
    }.minWithOrNull(compareBy(COUNTING_ORDER) { it.date })
}

/** Which kind counts first on one day at one time. */
private val KIND_ORDER = listOf(DateKind.Due, DateKind.TrialEnd, DateKind.Renewal, DateKind.Event)

private val COUNTING_ORDER = compareBy<MailDate>({ it.day }, { it.time }, { KIND_ORDER.indexOf(it.kind) })
