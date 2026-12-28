package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.jmapDecoding
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.ThreadObject
import com.otusfoss.mail.core.mail.mapInParallel
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mail.receivedTime
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.data.ListingPage
import com.otusfoss.mail.core.messages.data.ThreadView
import com.otusfoss.mail.core.messages.data.boxes
import com.otusfoss.mail.core.messages.data.inConversation
import com.otusfoss.mail.core.messages.data.memberIds
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.data.toMessage
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/** A list row, with when its email arrived, which orders rows across lists. */
internal class ListedRow(
    val message: MailMessage,
    val receivedAt: Instant,
    /** Whether a mailing list or newsletter sent it, from its list headers. */
    val fromList: Boolean = false,
)

/** The mailbox a list shows, and what its rows are mapped with. */
internal class ListedMailbox(
    val login: JmapLogin,
    val mailbox: MailFolder,
    val name: String,
    val view: ThreadView,
    val zone: TimeZone,
    val serverSite: String,
)

/** The cached row emails of some lists, their threads, and those threads' emails. */
internal class HeldMail(
    val rows: Map<String, EmailObject>,
    val threads: Map<String, ThreadObject>,
    val members: Map<String, EmailObject>,
) {
    /**
     * [listing]'s rows that pass [check]; it has more when it does and [more] allows. A row in several
     * of the listed mailboxes, [lists], shows under each, for the caller to merge.
     */
    suspend fun page(
        listing: Listing,
        lists: List<ListedMailbox>,
        check: ((ListedRow) -> Boolean)? = null,
        more: Boolean = true,
    ): ListingPage<ListedRow> =
        ListingPage(
            listing.ids
                .mapInParallel(Dispatchers.Default) { id ->
                    lists.mapNotNull { row(id, it, lists) }.filter { check?.invoke(it) ?: true }
                }.flatten(),
            listing.hasMore && more,
        )

    /** The row of email [id] in [list], one of the [lists] that show together. */
    fun row(
        id: String,
        list: ListedMailbox,
        lists: List<ListedMailbox> = emptyList(),
    ): ListedRow? {
        val row = rows[id]?.takeIf { list.mailbox.id in it.boxes } ?: return null
        // A list of emails, not conversations, shows each row as its own email.
        val thread =
            if (list.mailbox.role?.listsConversations == false) {
                emptyList()
            } else {
                threads[row.threadId]?.emailIds.orEmpty().mapNotNull { members[it] }
            }
        // A conversation row takes in no email a folder lists on its own, such as a scheduled reply.
        val others =
            lists
                .map { it.mailbox }
                .filter { it.id != list.mailbox.id && it.listsConversations == list.mailbox.listsConversations }
        val login = list.login
        val message =
            row
                .toMessage(
                    MailLocation(
                        list.name,
                        login.name,
                        login.id,
                        login.username,
                        mailboxId = list.mailbox.id,
                        mailboxRole = list.mailbox.role,
                    ),
                    list.zone,
                    list.serverSite,
                ).inConversation(row, thread, list.mailbox.id, list.view, list.zone, others)
        return ListedRow(message, row.receivedTime, row.fromList)
    }
}

/**
 * Thread emails come from the member objects, or from row objects for emails that are rows too. A
 * thread mostly holds its own row, so the [rowIds] just read are not read again.
 */
internal suspend fun MailCache.heldMail(
    loginId: String,
    rowIds: Set<String>,
): HeldMail {
    val rows = objects(loginId, CacheKind.Email, EmailObject.serializer(), rowIds)
    val threadIds =
        rows.values
            .map { it.threadId }
            .filter { it.isNotEmpty() }
            .toSet()
    val threads = objects(loginId, CacheKind.Thread, ThreadObject.serializer(), threadIds)
    val memberIds = threads.values.flatMap { it.emailIds }.toSet()
    val members = objects(loginId, CacheKind.Member, EmailObject.serializer(), memberIds)
    val rowMembers = objects(loginId, CacheKind.Email, EmailObject.serializer(), memberIds - members.keys - rows.keys)
    return HeldMail(rows, threads, rows + rowMembers + members)
}

/** How a thread of [login] counts in a list of the [chosen] ones of its [mailboxes]. */
internal fun threadView(
    login: JmapLogin,
    mailboxes: List<MailFolder>,
    chosen: List<MailFolder>,
    query: MailQuery,
) = ThreadView(
    shown = chosen.map { it.id }.toSet(),
    trashAndJunk = mailboxes.filter { it.isBin }.map { it.id }.toSet(),
    sent = mailboxes.filter { it.role == MailboxRole.Sent }.map { it.id }.toSet(),
    own = query.addresses[login.id].orEmpty() + login.username,
)

/**
 * The page of [listing], found across the [chosen] ones of [login]'s [mailboxes], mapped like
 * loaded rows. A row in several of them shows under each, for the caller to merge.
 */
internal suspend fun MailCache.foundPage(
    login: JmapLogin,
    mailboxes: List<MailFolder>,
    chosen: List<MailFolder>,
    query: MailQuery,
    listing: Listing,
    look: CachedView,
): ListingPage<ListedRow> {
    val held = heldMail(login.id, listing.ids.toSet())
    val view = threadView(login, mailboxes, chosen, query)
    return withContext(Dispatchers.Default) {
        jmapDecoding {
            val lists = chosen.map { ListedMailbox(login, it, it.mailboxName, view, look.zone, look.serverSite) }
            held.page(listing, lists)
        }
    }
}
