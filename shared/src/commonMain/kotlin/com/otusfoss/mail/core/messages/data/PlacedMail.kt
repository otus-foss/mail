package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.Mailboxes

/** Emails as [get] found them, and the account's [folders] to place them in. */
internal class PlacedMail(
    val folders: List<MailFolder>,
    val emails: List<EmailObject>,
) {
    private val listed = folders.map { it.id }.toSet()

    /** Whether every mailbox of [email] is one of the folders, so it can be placed. */
    fun knows(email: EmailObject): Boolean =
        email.mailboxIds
            .filterValues { it }
            .keys
            .all { it in listed }
}

/**
 * The emails [get] asks for, with the folders to place them in. The kept folders are read again once
 * when a mailbox is not among them; an email still unplaced then might be in Spam.
 */
internal suspend fun Mailboxes.sendPlaced(
    account: MailAccount,
    get: GetMethod<EmailObject>,
): PlacedMail {
    lateinit var emails: JmapCall<GetResult<EmailObject>>
    val (folders, response) = send(account) { emails = call(get) }
    val found = PlacedMail(folders, response[emails].list)
    return if (found.emails.all(found::knows)) found else PlacedMail(sync(account), found.emails)
}
