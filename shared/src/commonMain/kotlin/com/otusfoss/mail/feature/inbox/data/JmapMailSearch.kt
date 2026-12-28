package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.toMailFailure
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ListingPage
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.data.WaitingMail
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.UnavailableAccount
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/**
 * Searches all of a scope's mail on the server. Where a list asks for each mailbox apart, a search
 * asks each login one question about all of them, and then loads only the found mail the device
 * lacks. Logins answer in parallel and fail alone.
 */
internal class JmapMailSearch(
    private val connections: JmapConnections,
    private val cache: MailCache,
    private val waiting: WaitingMail,
    private val mailboxes: Mailboxes,
    private val zone: () -> TimeZone,
    private val sites: ServerSites,
    private val clock: Clock,
) {
    /** What each of [logins] finds for [asked], as one list. */
    suspend fun find(
        logins: List<JmapLogin>,
        asked: ServerSearch,
    ): InboxSnapshot {
        val answers = coroutineScope { logins.map { login -> async { answer(login, asked) } }.awaitAll() }
        return answers
            .flatMap { it.pages }
            .toSnapshot(asked.query, answers.mapNotNull { it.failure }, logins.count { asked.query.reads(it.id) })
    }

    private suspend fun answer(
        login: JmapLogin,
        asked: ServerSearch,
    ): SearchAnswer {
        val view = CachedView(clock.now(), zone(), sites.known(login))
        val conditions = emailConditions(asked.query, login.id, view.now, view.zone) ?: return SearchAnswer()
        return try {
            SearchAnswer(page(login, asked, conditions, view))
        } catch (error: JmapException) {
            SearchAnswer(failure = UnavailableAccount(login.name, error.toMailFailure(), cache.syncedAt(login.id)))
        }
    }

    /** What [login] finds; nothing when the scope reads none of its mailboxes. */
    private suspend fun page(
        login: JmapLogin,
        asked: ServerSearch,
        conditions: List<JmapFilter>,
        view: CachedView,
    ): List<ListingPage<ListedRow>> {
        val account = connections.mailAccount(login)
        val folders = mailboxes.of(account)
        val chosen = asked.scope.chosen(folders, login.id, asked.query)
        if (chosen.isEmpty()) return emptyList()
        // The server still holds the copies that waiting drafts replace or discard.
        val replaced = waiting.draftsOf(login.id).mapNotNull { it.draft.emailId }.toSet()
        // A query collapses conversations in all of its folders or in none, so those that list each email
        // ask apart. So does Drafts while it holds a replaced copy, which would stand for its conversation.
        val queries =
            chosen.groupBy {
                it.listsConversations to (replaced.isNotEmpty() && it.role == MailboxRole.Drafts)
            }
        return cache.withAccount(login.id) { kept ->
            queries.values.map { together ->
                val filter = mailFilter(together.map { it.id }, conditions + asked.search.conditions(view.zone))
                val listing = found(account, kept, filter, asked, together.first().listsConversations)
                val current = listing.copy(ids = listing.ids - replaced)
                kept.foundPage(login, folders, chosen, asked.query, current, view)
            }
        }
    }

    /**
     * The rows [filter] finds, with their mail in [kept]. Only loading mail waits its turn with a
     * running sync, so an answer the device already has the mail of shows at once.
     */
    private suspend fun found(
        account: MailAccount,
        kept: MailCache,
        filter: JmapFilter,
        asked: ServerSearch,
        conversations: Boolean,
    ): Listing {
        val lists =
            MailAccountLists(account, mailboxes, kept, ListLengths(asked.limit)) { clock.now().toEpochMilliseconds() }
        val listing = lists.find(filter, asked.query.filters.sort, conversations)
        val rowIds = listing.ids.toSet()
        if (lists.lacks(rowIds)) waiting.changes.syncing(account.login.id) { lists.keep(rowIds) }
        return listing
    }
}

/** The first [limit] rows of each login to find in [scope] for [query] and [search]. */
internal class ServerSearch(
    val scope: MailScope,
    val query: MailQuery,
    val search: InboxSearch,
    val limit: Int,
)

/** What one login found, or why it could not be asked; neither when the search reads none of its mail. */
private class SearchAnswer(
    val pages: List<ListingPage<ListedRow>> = emptyList(),
    val failure: UnavailableAccount? = null,
)
