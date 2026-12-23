package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.jmapDecoding
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.mailbox.inBin
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.data.ThreadView
import com.otusfoss.mail.core.messages.data.WaitingMail
import com.otusfoss.mail.core.messages.data.boxes
import com.otusfoss.mail.core.messages.data.mergedByThread
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.WaitingDraft
import com.otusfoss.mail.core.messages.domain.isDeviceDraftId
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.domain.UnavailableAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The rows of lists and of single mails, read from [cache]. A load from the server first brings
 * single mails up to date here; [JmapMailSource] does so for lists. The [waiting] drafts come from
 * the device.
 */
internal class JmapMailRows(
    private val connections: JmapConnections,
    private val cache: MailCache,
    private val waiting: WaitingMail,
    private val mailboxes: Mailboxes,
    private val zone: () -> TimeZone,
    private val sites: ServerSites,
) {
    /** The rows of [mails] that belong to [logins]; see [MailSource.rowsOf]. */
    suspend fun of(
        logins: List<JmapLogin>,
        mails: Set<MessageKey>,
        cached: Boolean,
    ): InboxSnapshot {
        val ids = mails.groupBy({ it.loginId }, { it.emailId }).mapValues { it.value.toSet() }
        val rows =
            coroutineScope {
                logins
                    .mapNotNull { login -> ids[login.id]?.let { async { rowsOf(login, it, cached) } } }
                    .awaitAll()
            }
        return InboxSnapshot(rows.flatMap { it.messages.mergedByThread() }, gone = rows.flatMap { it.gone }.toSet())
    }

    /**
     * The cached rows of [scope]'s lists in each of [logins], merged so no list shows rows past
     * where another list with more stops. A thread can be in several chosen mailboxes; it is listed
     * once, with all of their emails.
     */
    suspend fun listed(
        logins: List<JmapLogin>,
        scope: MailScope,
        query: MailQuery,
        now: Instant,
        unavailable: List<UnavailableAccount>,
        siteOf: suspend (JmapLogin) -> String,
    ): InboxSnapshot {
        val local = zone()
        val pages =
            coroutineScope {
                logins
                    .map { login ->
                        async {
                            val folders = mailboxes.cached(login.id)
                            val view = CachedView(now, local, siteOf(login))
                            val drafts = waiting.draftsOf(login.id)
                            cache.withAccount(login.id) { it.cachedPages(login, folders, scope, query, view, drafts) }
                        }
                    }.awaitAll()
                    .flatten()
            }
        return pages.toSnapshot(query, unavailable, logins.count { query.reads(it.id) })
    }

    private suspend fun rowsOf(
        login: JmapLogin,
        ids: Set<String>,
        cached: Boolean,
    ): InboxSnapshot {
        val gone = if (cached) emptySet() else bring(login, ids.filterNot(::isDeviceDraftId).toSet())
        val folders = mailboxes.cached(login.id)
        val view = CachedView(Clock.System.now(), zone(), sites.known(login.id))
        val drafts = waiting.draftsOf(login.id)
        val rows = cache.withAccount(login.id) { kept -> kept.rowsOf(login, folders, ids, view, drafts) }
        return InboxSnapshot(rows, gone = gone)
    }

    /** Brings the emails [ids] up to date, and gives those the server does not have. */
    private suspend fun bring(
        login: JmapLogin,
        ids: Set<String>,
    ): Set<MessageKey> =
        try {
            // A row names its folder, which a device that has not loaded this login yet does not know.
            if (mailboxes.cached(login.id).isEmpty()) mailboxes.of(connections.mailAccount(login))
            cache
                .withAccount(login.id) { kept ->
                    if (ids.isEmpty()) return@withAccount emptySet()
                    waiting.changes.syncing(login.id) { lists(login, kept).bring(ids) }
                }.map { MessageKey(login.id, it) }
                .toSet()
        } catch (expected: JmapException) {
            emptySet()
        }

    private suspend fun lists(
        login: JmapLogin,
        kept: MailCache,
    ) = MailAccountLists(connections.mailAccount(login), mailboxes, kept, page = 1) {
        Clock.System.now().toEpochMilliseconds()
    }
}

/**
 * [login]'s rows of the emails [ids] as the cache holds them, mapped like list rows. Each shows from
 * the inbox when it is there, else from the Archive, else from another of its [mailboxes] outside
 * Trash and Spam; one in none of them gives no row. The [waiting] drafts, which the server does not
 * have yet, show from Drafts.
 */
internal suspend fun MailCache.rowsOf(
    login: JmapLogin,
    mailboxes: List<MailFolder>,
    ids: Set<String>,
    view: CachedView,
    waiting: List<WaitingDraft>,
): List<MailMessage> {
    val held = heldMail(login.id, ids.filterNot(::isDeviceDraftId).toSet())
    val counted = mailboxes.filterNot { it.inBin(mailboxes) }.sortedBy { it.rank }
    val bins = mailboxes.filter { it.isBin }.map { it.id }.toSet()
    val sent = mailboxes.filter { it.role == MailboxRole.Sent }.map { it.id }.toSet()
    val listIn = { mailbox: MailFolder ->
        val threads = ThreadView(setOf(mailbox.id), bins, sent, own = setOf(login.username))
        val name = mailbox.role?.title ?: mailbox.mailboxName
        ListedMailbox(login, mailbox, name, threads, view.zone, view.serverSite)
    }
    val drafts = counted.firstOrNull { it.role == MailboxRole.Drafts }?.let(listIn)
    return try {
        withContext(Dispatchers.Default) {
            jmapDecoding {
                val rows =
                    held.rows.mapNotNull { (id, email) ->
                        counted.firstOrNull { it.id in email.boxes }?.let { held.row(id, listIn(it)) }
                    }
                val own =
                    waiting.filter { it.id in ids && !it.discarded }.mapNotNull { draft ->
                        drafts?.let(draft::row)
                    }
                (rows + own).map { it.message }
            }
        }
    } catch (expected: JmapException.NotJmap) {
        emptyList()
    }
}

private val MailFolder.rank: Int
    get() =
        when (role) {
            MailboxRole.Inbox -> 0
            MailboxRole.Archive -> 1
            else -> 2
        }

/** The row this draft shows in [list], the Drafts folder. */
internal fun WaitingDraft.row(list: ListedMailbox): ListedRow? =
    HeldMail(mapOf(id to toEmail(list.mailbox.id)), emptyMap(), emptyMap()).row(id, list)
