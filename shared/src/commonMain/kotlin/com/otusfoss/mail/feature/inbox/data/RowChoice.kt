package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.isDraft
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.outsideBins
import com.otusfoss.mail.core.messages.data.boxes
import kotlin.time.Instant

/** A row a mail's conversation can show: the email [emailId] in [folder]. */
internal class RowChoice(
    val emailId: String,
    val folder: MailFolder,
)

/**
 * The rows that can stand for [email], the best first: the one its folder's list shows, then its
 * own, for a device that does not hold that one yet. A mail in none of [counted] has none.
 */
internal fun HeldMail.rowsFor(
    email: EmailObject,
    counted: List<MailFolder>,
): List<RowChoice> {
    val own = counted.firstOrNull { it.id in email.boxes }?.let { RowChoice(email.id, it) } ?: return emptyList()
    return listOfNotNull(listRowOf(email, counted), own).distinctBy { it.emailId }
}

/**
 * The row a list shows for the conversation of [email]: the newest mail in the first of [counted]
 * that any of its mails is in. A draft, and a mail in a folder that lists each email, has none but
 * its own.
 */
private fun HeldMail.listRowOf(
    email: EmailObject,
    counted: List<MailFolder>,
): RowChoice? {
    val thread = listOf(email) + threads[email.threadId]?.emailIds.orEmpty().mapNotNull { members[it] }
    val folder = counted.first { folder -> thread.any { folder.id in it.boxes } }
    val listedEach = folder.role?.listsConversations == false && folder.id in email.boxes
    if (email.isDraft || listedEach) return null
    val newest = thread.filter { folder.id in it.boxes }.maxBy { it.received ?: Instant.DISTANT_PAST }
    return RowChoice(newest.id, folder)
}

/** The mails [rowsFor] puts before those of [ids], whose rows a load has to bring. */
internal suspend fun MailCache.newerRowsOf(
    loginId: String,
    mailboxes: List<MailFolder>,
    ids: Set<String>,
): Set<String> {
    val asked = heldMail(loginId, ids)
    val counted = mailboxes.shownFromFirst()
    return asked.rows.values
        .mapNotNull { asked.rowsFor(it, counted).firstOrNull()?.emailId }
        .toSet() - ids
}

/** These folders outside Trash and Spam, in the order a row's folder is chosen. */
internal fun List<MailFolder>.shownFromFirst(): List<MailFolder> = outsideBins().sortedWith(SHOWN_FROM_FIRST)

/** A folder that stays quiet, such as Sent, comes last, so that mail also filed elsewhere shows from there. */
private val SHOWN_FROM_FIRST =
    compareBy<MailFolder>(
        { it.role != MailboxRole.Inbox },
        { it.role != MailboxRole.Archive },
        { it.role?.staysQuiet == true },
    )
