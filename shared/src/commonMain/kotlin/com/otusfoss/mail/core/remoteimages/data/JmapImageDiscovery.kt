package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.jmap.ChangesMethod
import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGES
import com.otusfoss.mail.core.remoteimages.domain.PrefetchCandidate
import com.otusfoss.mail.core.remoteimages.domain.PrefetchRule

/** What one login's discovery found: the `Email` [state] to follow next, and each new message's image addresses. */
class Discovery(
    val state: String,
    val images: Map<String, List<String>> = emptyMap(),
)

/**
 * Finds the new mail of a login whose images the relay route fetches. It follows the login's own
 * `Email` state with `Email/changes` (RFC 8620, section 5.2), reads what [PrefetchRule] needs of
 * the created mail, and then the HTML of the mail the rule allows (RFC 8621, section 4.2), a few
 * messages a request and up to [MAX_HTML_BYTES] a part. [imageUrls] picks a message's image
 * addresses from its HTML, the seam where tracking pixels are left out. A first run, a server that
 * forgot the state, or a login far behind starts from now and finds nothing, so old mail is never
 * fetched. A message whose body cannot be read is passed over, so the state still moves on; when
 * none of a run's bodies read, the state stays for a few runs, since the fault is likely not the
 * mail's.
 */
class JmapImageDiscovery(
    private val connections: JmapConnections,
    private val mailboxes: Mailboxes,
    private val serverSite: suspend (JmapLogin) -> String,
    private val knownPeople: suspend (String) -> Set<EmailAddressKey>?,
    private val imageUrls: (String) -> List<String>,
) {
    /** Each login's state whose new bodies could not be read, and in how many runs in a row; runs never overlap. */
    private val unread = mutableMapOf<String, Pair<String?, Int>>()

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
            val created = changes.created.takeLast(MAX_CREATED)
            val allowed = allowed(account, created, rule) ?: return@jmapCallOr null
            val bodies = account.prefetchHtml(allowed) ?: unreadBodies(login.id, since) ?: return@jmapCallOr null
            unread.remove(login.id)
            val images = bodies.mapValues { (_, html) -> imageUrls(html).take(MAX_MESSAGE_IMAGES) }
            Discovery(changes.state, images.filterValues { it.isNotEmpty() })
        }

    /**
     * Which of [login]'s queued [emailIds] [rule] still allows right before their images are fetched:
     * mail since moved to Spam, Trash, or the user's own folders, destroyed, or from a sender the rule
     * no longer allows is left out. Null when the server or the people the user knows could not be
     * read, so nothing is fetched or dropped this time.
     */
    suspend fun stillQueued(
        login: JmapLogin,
        emailIds: List<String>,
        rule: PrefetchRule,
    ): Set<String>? =
        jmapCallOr(null) {
            if (!rule.allowsAny) return@jmapCallOr emptySet()
            allowed(connections.mailAccount(login), emailIds, rule)?.toSet()
        }

    /**
     * What a run that could read none of [loginId]'s new bodies since [since] goes on with: null,
     * which keeps the state for the next run, until [MAX_UNREAD_RUNS] runs in a row failed on the
     * same mail; then no bodies, so mail that never reads cannot hold discovery up for good.
     */
    private fun unreadBodies(
        loginId: String,
        since: String?,
    ): Map<String, String>? {
        val (state, runs) = unread[loginId]?.takeIf { it.first == since } ?: (since to 0)
        unread[loginId] = state to runs + 1
        return if (runs + 1 >= MAX_UNREAD_RUNS) emptyMap() else null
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
     * The ids of the mail in [ids] that [rule] allows; null when the rule needs the people the user
     * knows and they could not be read.
     */
    private suspend fun allowed(
        account: MailAccount,
        ids: List<String>,
        rule: PrefetchRule,
    ): List<String>? {
        val candidates =
            mailboxes
                .prefetchCandidates(account, ids, serverSite(account.login))
                .filter(rule::mayQueue)
        val needsKnown = rule.needsKnownPeople && candidates.isNotEmpty()
        val known = if (needsKnown) knownPeople(account.login.id) ?: return null else emptySet()
        return candidates.filter { rule.queues(it, known) }.map(PrefetchCandidate::emailId)
    }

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

        /** How many runs in a row keep a login's state while none of its new bodies read. */
        const val MAX_UNREAD_RUNS = 3
    }
}
