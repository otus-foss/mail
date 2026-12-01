package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapException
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
import com.otusfoss.mail.core.messages.data.isHtml
import com.otusfoss.mail.core.messages.data.toSender
import com.otusfoss.mail.core.messages.domain.isVerified
import com.otusfoss.mail.core.remoteimages.domain.PrefetchCandidate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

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
        val (folders, response) =
            send(account) {
                emails =
                    call(GetMethod(EmailType, account.id, JmapIds.Of(batch), RULE_PROPERTIES))
            }
        val found = response[emails].list
        val known = Places(folders)
        val places = if (found.all(known::knows)) known else Places(sync(account))
        found.filter(places::knows).mapNotNull { it.candidate(account.login.id, places, site) }
    }

/**
 * The HTML of each of [ids], up to [MAX_HTML_BYTES] a part, as the Read view joins it, a few
 * messages a request. A request the server cannot answer, such as for a body too large or broken,
 * is asked again one message at a time, and a message that still fails has none, so one message
 * never holds up the login's mail. A connection or sign-in failure still throws.
 */
internal suspend fun MailAccount.prefetchHtml(ids: List<String>): Map<String, String> =
    ids
        .chunked(minOf(session.getBatch, BODY_BATCH))
        .flatMap { batch ->
            bodiesOrNull(batch)?.toList() ?: batch.map { id -> id to bodiesOrNull(listOf(id))?.get(id).orEmpty() }
        }.toMap()

/** The HTML of [ids] in one request; null when the server could not give it. */
private suspend fun MailAccount.bodiesOrNull(ids: List<String>): Map<String, String>? =
    try {
        connection
            .call(GetMethod(EmailType, id, JmapIds.Of(ids), BODY_PROPERTIES, BODY_ARGUMENTS))
            .list
            .associate { it.id to it.html() }
    } catch (expected: JmapException.ResponseTooLarge) {
        null
    } catch (expected: JmapException.NotJmap) {
        null
    } catch (expected: JmapException.MethodError) {
        null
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

/** The HTML parts' text joined, as the Read view shows it. */
private fun EmailObject.html(): String =
    htmlBody
        .orEmpty()
        .filter { it.isHtml }
        .mapNotNull { part -> part.partId?.let { bodyValues[it]?.value } }
        .joinToString("\n")

/** The roles of the user's own mail, which no sender wrote to them. */
private val OWN_ROLES = setOf(MailboxRole.Drafts, MailboxRole.Sent, MailboxRole.Scheduled)

/** The `outbox` role (RFC 8621, section 2), which Mail keeps no place of its own for. */
private const val OUTBOX_ROLE = "outbox"

/**
 * The longest HTML part a discovery reads, the same as the Read view's, which shows no more. The
 * image tags before a cut still count.
 */
internal const val MAX_HTML_BYTES = 1_000_000

/** How many bodies one request reads at most, so an answer stays far below the client's limit. */
private const val BODY_BATCH = 4

private val RULE_PROPERTIES =
    listOf("id", "mailboxIds", "keywords", "from", "receivedAt", AUTHENTICATION_RESULTS_PROPERTY)
private val BODY_PROPERTIES = listOf("id", "htmlBody", "bodyValues")
private val BODY_ARGUMENTS =
    mapOf(
        "bodyProperties" to JsonArray(listOf("partId", "type").map(::JsonPrimitive)),
        "fetchHTMLBodyValues" to JsonPrimitive(true),
        "maxBodyValueBytes" to JsonPrimitive(MAX_HTML_BYTES),
    )
