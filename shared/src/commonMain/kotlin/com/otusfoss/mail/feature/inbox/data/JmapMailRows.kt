package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.jmapDecoding
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.toMailFailure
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
import com.otusfoss.mail.core.messages.domain.WaitingDraft
import com.otusfoss.mail.core.messages.domain.isDeviceDraftId
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.domain.UnavailableAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/**
 * The rows of single mails, read from [cache] like a list's, which a load from the server first
 * brings up to date. The [waiting] drafts come from the device.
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
        listed: Boolean,
    ): InboxSnapshot {
        val ids = mails.groupBy({ it.loginId }, { it.emailId }).mapValues { it.value.toSet() }
        val rows =
            coroutineScope {
                logins
                    .mapNotNull { login -> ids[login.id]?.let { async { rowsOf(login, it, cached, listed) } } }
                    .awaitAll()
            }
        return InboxSnapshot(
            rows.flatMap { it.messages.mergedByThread() },
            unavailable = rows.flatMap { it.unavailable },
            accounts = logins.size,
            gone = rows.flatMap { it.gone }.toSet(),
        )
    }

    private suspend fun rowsOf(
        login: JmapLogin,
        ids: Set<String>,
        cached: Boolean,
        listed: Boolean,
    ): InboxSnapshot {
        val asked = ids.filterNot(::isDeviceDraftId).toSet()
        val brought = if (cached) InboxSnapshot(emptyList()) else bring(login, asked, listed)
        val folders = mailboxes.cached(login.id)
        val view = CachedView(Clock.System.now(), zone(), sites.known(login.id))
        val drafts = waiting.draftsOf(login.id)
        val rows = cache.withAccount(login.id) { kept -> kept.rowsOf(login, folders, ids, view, drafts) }
        return brought.copy(messages = rows)
    }

    /**
     * Brings the emails [ids] up to date, and tells which the server does not have, or why the
     * account could not be asked. Once the login's lists are [listed], only those the device lacks
     * are asked for.
     */
    private suspend fun bring(
        login: JmapLogin,
        ids: Set<String>,
        listed: Boolean,
    ): InboxSnapshot =
        try {
            // A row names its folder, which a device that has not loaded this login yet does not know.
            if (mailboxes.cached(login.id).isEmpty()) mailboxes.of(connections.mailAccount(login))
            val gone =
                cache.withAccount(login.id) { kept ->
                    val wanted = if (listed) ids - kept.read(login.id, CacheKind.Email, ids).keys else ids
                    if (wanted.isEmpty()) return@withAccount emptySet()
                    waiting.changes.syncing(login.id) { lists(login, kept).bring(wanted, listed) }
                }
            InboxSnapshot(emptyList(), gone = gone.map { MessageKey(login.id, it) }.toSet())
        } catch (error: JmapException) {
            val unavailable = UnavailableAccount(login.name, error.toMailFailure(), cache.syncedAt(login.id))
            InboxSnapshot(emptyList(), listOf(unavailable))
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
 * Trash and Spam, with Sent, Drafts, and Scheduled last; one in none of them gives no row. The
 * [waiting] drafts, which the server does not have yet, show from Drafts.
 */
internal suspend fun MailCache.rowsOf(
    login: JmapLogin,
    mailboxes: List<MailFolder>,
    ids: Set<String>,
    view: CachedView,
    waiting: List<WaitingDraft>,
): List<MailMessage> {
    val held = heldMail(login.id, ids.filterNot(::isDeviceDraftId).toSet())
    val counted = mailboxes.filterNot { it.inBin(mailboxes) }.sortedWith(SHOWN_FROM_FIRST)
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

/** A folder that stays quiet, such as Sent, comes last, so that mail also filed elsewhere shows from there. */
private val SHOWN_FROM_FIRST =
    compareBy<MailFolder>(
        { it.role != MailboxRole.Inbox },
        { it.role != MailboxRole.Archive },
        { it.role?.staysQuiet == true },
    )

/** The row this draft shows in [list], the Drafts folder. */
internal fun WaitingDraft.row(list: ListedMailbox): ListedRow? =
    HeldMail(mapOf(id to toEmail(list.mailbox.id)), emptyMap(), emptyMap()).row(id, list)
