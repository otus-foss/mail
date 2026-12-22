package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.mail.core.mail.ENVELOPE_PROPERTIES
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.isDraft
import com.otusfoss.mail.core.mail.received
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.mailbox.ancestors
import com.otusfoss.mail.core.messages.data.sendPlaced
import com.otusfoss.mail.core.messages.data.toSender
import com.otusfoss.mail.core.messages.data.verifiedDomain
import com.otusfoss.mail.core.remoteimages.domain.PrefetchCandidate

/**
 * The emails [ids] of [account] as the prefetch rule sees them, read with only what the rule needs;
 * an email the server no longer has is left out. [site] is the server's domain whose
 * `Authentication-Results` count. An email in a mailbox the kept folders do not list has them read
 * again once; one still unplaced is left out, since it might be in Spam.
 */
internal suspend fun Mailboxes.prefetchCandidates(
    account: MailAccount,
    ids: List<String>,
    site: String,
): List<PrefetchCandidate> =
    ids.chunked(account.session.getBatch).flatMap { batch ->
        val found = sendPlaced(account, GetMethod(EmailType, account.id, JmapIds.Of(batch), ENVELOPE_PROPERTIES))
        val places = Places(found.folders)
        found.emails.filter(found::knows).mapNotNull { it.candidate(account.login.id, places, site) }
    }

/**
 * Where the prefetch skips mail: Spam and Trash and the folders under them, as the folder list
 * counts them, and the user's own mail.
 */
private class Places(
    private val folders: List<MailFolder>,
) {
    val bins =
        folders
            .filter { folder ->
                (listOf(folder) + ancestors(folders, folder)).any { it.isBin }
            }.map { it.id }
            .toSet()
    val own = folders.filter { it.role in OWN_ROLES || it.otherRole == OUTBOX_ROLE }.map { it.id }.toSet()
}

/** This email as the rule sees it; null when its date does not read, since then no rule can place it. */
private fun EmailObject.candidate(
    loginId: String,
    places: Places,
    site: String,
): PrefetchCandidate? {
    val time = received ?: return null
    val sender = from?.firstOrNull().toSender(loginId)
    val verified = verifiedDomain(site) != null
    val boxes = mailboxIds.filterValues { it }.keys
    val own = isDraft || boxes.any { it in places.own }
    return PrefetchCandidate(id, sender.address, verified, time, boxes.any { it in places.bins }, own)
}

/** The roles of the user's own mail, which no sender wrote to them. */
private val OWN_ROLES = setOf(MailboxRole.Drafts, MailboxRole.Sent, MailboxRole.Scheduled)

/** The `outbox` role (RFC 8621, section 2), which Mail keeps no place of its own for. */
private const val OUTBOX_ROLE = "outbox"
