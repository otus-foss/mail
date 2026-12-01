package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.mail.core.mail.AUTHENTICATION_RESULTS_PROPERTY
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.isDraft
import com.otusfoss.mail.core.mail.received
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.mailbox.ancestors
import com.otusfoss.mail.core.messages.data.dmarcPassDomain
import com.otusfoss.mail.core.messages.data.toSender
import com.otusfoss.mail.core.messages.domain.isVerified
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
        lateinit var emails: JmapCall<GetResult<EmailObject>>
        val get = GetMethod(EmailType, account.id, JmapIds.Of(batch), RULE_PROPERTIES)
        val (folders, response) = send(account) { emails = call(get) }
        val found = response[emails].list
        val known = Places(folders)
        val places = if (found.all(known::knows)) known else Places(sync(account))
        found.filter(places::knows).mapNotNull { it.candidate(account.login.id, places, site) }
    }

/**
 * Where the prefetch skips mail: Spam and Trash and the folders under them, as the folder list
 * counts them, and the user's own mail.
 */
private class Places(
    private val folders: List<MailFolder>,
) {
    private val listed = folders.map { it.id }.toSet()
    val bins =
        folders
            .filter { folder ->
                (listOf(folder) + ancestors(folders, folder)).any { it.isBin }
            }.map { it.id }
            .toSet()
    val own = folders.filter { it.role in OWN_ROLES || it.otherRole == OUTBOX_ROLE }.map { it.id }.toSet()

    /** Whether every mailbox of [email] is one of the folders, so it can be placed. */
    fun knows(email: EmailObject): Boolean =
        email.mailboxIds
            .filterValues { it }
            .keys
            .all { it in listed }
}

/** This email as the rule sees it; null when its date does not read, since then no rule can place it. */
private fun EmailObject.candidate(
    loginId: String,
    places: Places,
    site: String,
): PrefetchCandidate? {
    val time = received ?: return null
    val sender = from?.firstOrNull().toSender(loginId)
    val verified = sender.copy(brandDomain = dmarcPassDomain(authenticationResults, sender.address, site)).isVerified
    val boxes = mailboxIds.filterValues { it }.keys
    val own = isDraft || boxes.any { it in places.own }
    return PrefetchCandidate(id, sender.address, verified, time, boxes.any { it in places.bins }, own)
}

/** The roles of the user's own mail, which no sender wrote to them. */
private val OWN_ROLES = setOf(MailboxRole.Drafts, MailboxRole.Sent, MailboxRole.Scheduled)

/** The `outbox` role (RFC 8621, section 2), which Mail keeps no place of its own for. */
private const val OUTBOX_ROLE = "outbox"

private val RULE_PROPERTIES =
    listOf("id", "mailboxIds", "keywords", "from", "receivedAt", AUTHENTICATION_RESULTS_PROPERTY)
