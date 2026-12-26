package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.jmapDecoding
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.isDraft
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
    private val lengths: ListLengths,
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

    /**
     * The cached rows of [scope]'s lists in each of [logins], merged so no list shows rows past
     * where another list with more stops. A thread can be in several chosen mailboxes; it is listed
     * once, with all of their emails. Lists show as far as this process has scrolled them, or
     * [whole], every row the device has.
     */
    suspend fun listed(
        logins: List<JmapLogin>,
        scope: MailScope,
        query: MailQuery,
        now: Instant,
        unavailable: List<UnavailableAccount> = emptyList(),
        whole: Boolean = false,
        siteOf: suspend (JmapLogin) -> String = { sites.known(it.id) },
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
                            val shown = { key: String, listing: Listing ->
                                if (whole) listing else lengths.shown(login.id, key, listing)
                            }
                            cache.withAccount(login.id) {
                                it.cachedPages(login, folders, scope, query, view, drafts, shown)
                            }
                        }
                    }.awaitAll()
                    .flatten()
            }
        return pages.toSnapshot(query, unavailable, logins.count { query.reads(it.id) })
    }

    /**
     * The mail on the device for a choice the server cannot tell. With none of it there, the device
     * may just not have loaded it, so the count stays unknown rather than 0.
     */
    suspend fun count(
        logins: List<JmapLogin>,
        scope: MailScope,
        query: MailQuery,
        now: Instant,
    ): Long? =
        listed(logins, scope, query, now, whole = true)
            .messages
            .size
            .takeIf { it > 0 }
            ?.toLong()

    private suspend fun rowsOf(
        login: JmapLogin,
        ids: Set<String>,
        cached: Boolean,
        listed: Boolean,
    ): InboxSnapshot {
        val asked = ids.filterNot(::isDeviceDraftId).toSet()
        val brought = if (cached) InboxSnapshot(emptyList()) else bringRows(login, asked, listed)
        val folders = mailboxes.cached(login.id)
        val view = CachedView(Clock.System.now(), zone(), sites.known(login.id))
        val drafts = waiting.draftsOf(login.id)
        val rows = cache.withAccount(login.id) { kept -> kept.rowsOf(login, folders, ids, view, drafts) }
        return brought.copy(messages = rows)
    }

    /**
     * Brings the emails [ids] up to date as [bring] does, and then the newer mail of their
     * conversations that their rows are.
     */
    private suspend fun bringRows(
        login: JmapLogin,
        ids: Set<String>,
        listed: Boolean,
    ): InboxSnapshot {
        val brought = bring(login, ids, listed)
        if (brought.unavailable.isNotEmpty()) return brought
        val folders = mailboxes.cached(login.id)
        val rows = cache.withAccount(login.id) { kept -> kept.newerRowsOf(login.id, folders, ids) }
        return brought.copy(unavailable = bring(login, rows, listed = true).unavailable)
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
    ) = MailAccountLists(connections.mailAccount(login), mailboxes, kept, ListLengths(page = 1)) {
        Clock.System.now().toEpochMilliseconds()
    }
}

/**
 * [login]'s rows of the conversations of the emails [ids] as the cache holds them, mapped like list
 * rows: each is the row its folder's list shows, see [rowsFor]. An email in no folder but Trash or
 * Spam gives no row. The [waiting] drafts, which the server does not have yet, show from Drafts.
 */
internal suspend fun MailCache.rowsOf(
    login: JmapLogin,
    mailboxes: List<MailFolder>,
    ids: Set<String>,
    view: CachedView,
    waiting: List<WaitingDraft>,
): List<MailMessage> {
    val asked = heldMail(login.id, ids.filterNot(::isDeviceDraftId).toSet())
    val counted = mailboxes.shownFromFirst()
    val choices = asked.rows.values.map { asked.rowsFor(it, counted) }
    val held = heldMail(login.id, asked.rows.keys + choices.flatten().map { it.emailId })
    val shown = choices.mapNotNull { rows -> rows.firstOrNull { it.emailId in held.rows } }.distinctBy { it.emailId }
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
                val rows = shown.mapNotNull { held.row(it.emailId, listIn(it.folder)) }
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

/** A row a mail's conversation can show: the email [emailId] in [folder]. */
private class RowChoice(
    val emailId: String,
    val folder: MailFolder,
)

/**
 * The rows that can stand for [email], the best first: the one its folder's list shows, then its
 * own, for a device that does not hold that one yet. A mail in none of [counted] has none.
 */
private fun HeldMail.rowsFor(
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
private suspend fun MailCache.newerRowsOf(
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
private fun List<MailFolder>.shownFromFirst(): List<MailFolder> =
    filterNot {
        it.inBin(this)
    }.sortedWith(SHOWN_FROM_FIRST)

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
