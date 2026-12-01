package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.jmap.ChangesMethod
import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.mail.AUTHENTICATION_RESULTS_PROPERTY
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.received
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.dmarcPassDomain
import com.otusfoss.mail.core.messages.data.isHtml
import com.otusfoss.mail.core.messages.data.toSender
import com.otusfoss.mail.core.messages.domain.isVerified
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGES
import com.otusfoss.mail.core.remoteimages.domain.PrefetchCandidate
import com.otusfoss.mail.core.remoteimages.domain.PrefetchRule
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** What one login's discovery found: the `Email` [state] to follow next, and each new message's image addresses. */
class Discovery(
    val state: String,
    val images: Map<String, List<String>> = emptyMap(),
)

/**
 * Finds the new mail of a login whose images the relay route fetches. It follows the login's own
 * `Email` state with `Email/changes` (RFC 8620, section 5.2), reads what [PrefetchRule] needs of
 * the created mail, and then the HTML of the mail the rule allows (RFC 8621, section 4.2), up to
 * [MAX_HTML_BYTES] a part. [imageUrls] picks a message's image addresses from its HTML, the seam
 * where tracking pixels are left out. A first run, a server that forgot the state, or a login far
 * behind starts from now and finds nothing, so old mail is never fetched.
 */
class JmapImageDiscovery(
    private val connections: JmapConnections,
    private val mailboxes: Mailboxes,
    private val serverSite: suspend (JmapLogin) -> String,
    private val knownPeople: suspend (String) -> Set<EmailAddressKey>?,
    private val imageUrls: (String) -> List<String>,
) {
    /** [login]'s new mail since [since] under [rule]; null when the login failed and its state stays. */
    suspend fun discover(
        login: JmapLogin,
        since: String?,
        rule: PrefetchRule,
    ): Discovery? =
        jmapCallOr(null) {
            val account = connections.mailAccount(login)
            val changes = since?.let { changesSince(account, it) } ?: return@jmapCallOr startFromNow(account)
            if (!rule.allowsAny || changes.created.isEmpty()) return@jmapCallOr Discovery(changes.state)
            val images = queued(account, changes.created.takeLast(MAX_CREATED), rule) ?: return@jmapCallOr null
            Discovery(changes.state, images)
        }

    private suspend fun startFromNow(account: MailAccount): Discovery =
        Discovery(account.connection.call(GetMethod(EmailType, account.id, JmapIds.Of(emptyList()))).state)

    /**
     * Every page of changes since [since]; null when the server forgot that state or the login is
     * more than [MAX_PAGES] pages behind, so it starts again from now.
     */
    private suspend fun changesSince(
        account: MailAccount,
        since: String,
    ): Changes? =
        try {
            changePages(account, since)
        } catch (error: JmapException.MethodError) {
            if (error.type != CANNOT_CALCULATE_CHANGES) throw error
            null
        }

    private suspend fun changePages(
        account: MailAccount,
        since: String,
    ): Changes? {
        var changes = Changes(since)
        repeat(MAX_PAGES) {
            val page = account.connection.call(ChangesMethod(EmailType, account.id, changes.state, MAX_CHANGES))
            changes = Changes(page.newState, changes.created + page.created)
            if (!page.hasMoreChanges) return changes
        }
        return null
    }

    /**
     * The image addresses of the mail in [ids] that [rule] allows; null when the rule needs the
     * people the user knows and they could not be read, so the next run tries again.
     */
    private suspend fun queued(
        account: MailAccount,
        ids: List<String>,
        rule: PrefetchRule,
    ): Map<String, List<String>>? {
        val site = serverSite(account.login)
        val candidates =
            ids
                .chunked(account.session.getBatch)
                .flatMap { batch -> candidates(account, batch, site) }
                .filter(rule::mayQueue)
        val needsKnown = rule.needsKnownPeople && candidates.isNotEmpty()
        val known = if (needsKnown) knownPeople(account.login.id) ?: return null else emptySet()
        return candidates
            .filter { rule.queues(it, known) }
            .map { it.emailId }
            .chunked(BODY_BATCH)
            .flatMap { batch -> htmlOf(account, batch) }
            .associate { (id, html) -> id to imageUrls(html).take(MAX_MESSAGE_IMAGES) }
            .filterValues { it.isNotEmpty() }
    }

    private suspend fun candidates(
        account: MailAccount,
        ids: List<String>,
        site: String,
    ): List<PrefetchCandidate> {
        lateinit var emails: JmapCall<GetResult<EmailObject>>
        val (folders, response) =
            mailboxes.send(
                account,
            ) { emails = call(GetMethod(EmailType, account.id, JmapIds.Of(ids), RULE_PROPERTIES)) }
        val bins = folders.filter(MailFolder::isBin).map { it.id }.toSet()
        return response[emails].list.mapNotNull { it.candidate(account.login.id, bins, site) }
    }

    private suspend fun htmlOf(
        account: MailAccount,
        ids: List<String>,
    ): List<Pair<String, String>> =
        account.connection
            .call(GetMethod(EmailType, account.id, JmapIds.Of(ids), BODY_PROPERTIES, BODY_ARGUMENTS))
            .list
            .map { email -> email.id to email.html() }

    private class Changes(
        val state: String,
        val created: List<String> = emptyList(),
    )

    private companion object {
        const val CANNOT_CALCULATE_CHANGES = "cannotCalculateChanges"
        const val MAX_CHANGES = 100

        /** Pages carry only ids; a login further behind starts again from now. */
        const val MAX_PAGES = 50

        /** The newest created mail one run looks at, after a long time offline. */
        const val MAX_CREATED = 500

        /** How many HTML bodies one request reads, so a run holds few large bodies at once. */
        const val BODY_BATCH = 4

        /** The longest HTML part read, the same as the Read view's inline image limit. */
        const val MAX_HTML_BYTES = 12 * 1024 * 1024

        val RULE_PROPERTIES = listOf("id", "mailboxIds", "from", "receivedAt", AUTHENTICATION_RESULTS_PROPERTY)
        val BODY_PROPERTIES = listOf("id", "receivedAt", "htmlBody", "bodyValues")
        val BODY_ARGUMENTS =
            mapOf(
                "bodyProperties" to JsonArray(listOf("partId", "type").map(::JsonPrimitive)),
                "fetchHTMLBodyValues" to JsonPrimitive(true),
                "maxBodyValueBytes" to JsonPrimitive(MAX_HTML_BYTES),
            )
    }
}

/** This email as the rule sees it; null when its date does not read, since then no rule can place it. */
private fun EmailObject.candidate(
    loginId: String,
    bins: Set<String>,
    site: String,
): PrefetchCandidate? {
    val time = received ?: return null
    val sender = from?.firstOrNull().toSender(loginId)
    val verified = sender.copy(brandDomain = dmarcPassDomain(authenticationResults, sender.address, site)).isVerified
    return PrefetchCandidate(id, sender.address, verified, time, mailboxIds.any { it.value && it.key in bins })
}

/** The HTML parts' text joined, as the Read view shows it. */
private fun EmailObject.html(): String =
    htmlBody
        .orEmpty()
        .filter { it.isHtml }
        .mapNotNull { part -> part.partId?.let { bodyValues[it]?.value } }
        .joinToString("\n")
