package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.toMailFailure
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.WaitingMail
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.UnavailableAccount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Brings the lists of one login in [cache] up to date, or makes them a page longer. Older rows the
 * device has come from it, without asking the server where the list follows the server's changes.
 */
internal class JmapMailSync(
    private val connections: JmapConnections,
    private val cache: MailCache,
    private val waiting: WaitingMail,
    private val mailboxes: Mailboxes,
    private val lengths: ListLengths,
    private val zone: () -> TimeZone,
    private val clock: Clock,
) {
    private val whole = MutableStateFlow(emptySet<Pair<MailScope, MailQuery>>())

    /** The saved lists each list has read, by login and key. */
    private val read = MutableStateFlow(emptyMap<Pair<MailScope, MailQuery>, Set<Pair<String, String>>>())

    /** Why the last request for each login failed, which a page from the device alone still tells. */
    private val unreached = MutableStateFlow(emptyMap<String, UnavailableAccount>())

    /** Shows every row the device has of these lists from now on, or no longer when not [on]. */
    fun showWhole(
        scope: MailScope,
        query: MailQuery,
        on: Boolean,
        fromStart: Boolean,
    ): Int? {
        whole.update { if (on) it + (scope to query) else it - (scope to query) }
        return lengths.page.takeIf { fromStart && lengths.cut(read.value[scope to query].orEmpty()) }
    }

    fun isWhole(
        scope: MailScope,
        query: MailQuery,
    ): Boolean = scope to query in whole.value

    /**
     * Refreshes the lists of [login], or loads their [nextPage]. Gives why it could not, or null
     * when it did or the query reads none of the login.
     */
    suspend fun bring(
        login: JmapLogin,
        scope: MailScope,
        query: MailQuery,
        now: Instant,
        nextPage: Boolean,
    ): UnavailableAccount? {
        val conditions = emailConditions(query, login.id, now, zone()) ?: return null
        val known = scope.listingQueries(mailboxes.cached(login.id), login.id, query, conditions)
        val keys = known.map { login.id to it.key }
        read.update { it + ((scope to query) to it[scope to query].orEmpty() + keys) }
        if (isWhole(scope, query)) lengths.showAll(login.id, known.map { it.key })
        val older = if (nextPage) cache.showOlder(login.id, known, lengths, certain = true) else emptyMap()
        val held = nextPage && holdsPage(login.id, known, older)
        val failure =
            if (held) {
                unreached.value[login.id]
            } else {
                failureOf(login) { sync(login, scope, query, conditions, older.takeIf { nextPage }) }
            }
        unreached.update { if (failure == null) it - login.id else it + (login.id to failure) }
        if (failure != null && nextPage && !held) {
            cache.showOlder(login.id, known.filter { it.key !in older }, lengths, certain = false)
        }
        return failure
    }

    private suspend fun failureOf(
        login: JmapLogin,
        request: suspend () -> Unit,
    ): UnavailableAccount? =
        try {
            request()
            null
        } catch (error: JmapException) {
            UnavailableAccount(login.name, error.toMailFailure(), cache.syncedAt(login.id))
        }

    /** Whether the [older] rows are the whole next page of [queries], so the server has nothing to add. */
    private suspend fun holdsPage(
        loginId: String,
        queries: List<ListingQuery>,
        older: Map<String, OlderRows>,
    ): Boolean {
        if (older.isEmpty() || older.values.any { it.held < it.ids.size }) return false
        val rest = queries.filter { it.key !in older }
        val saved = cache.listings(loginId, rest)
        return rest.all { saved[it.key]?.hasMore == false }
    }

    /**
     * Brings the lists of [login] up to date, or loads their next page after the [older] rows the
     * device added; null for a refresh, which also shows the drafts it stored.
     */
    private suspend fun sync(
        login: JmapLogin,
        scope: MailScope,
        query: MailQuery,
        conditions: List<JmapFilter>,
        older: Map<String, OlderRows>?,
    ) = cache.withAccount(login.id) { accountCache ->
        val lists =
            MailAccountLists(connections.mailAccount(login), mailboxes, accountCache, lengths) {
                clock.now().toEpochMilliseconds()
            }
        val waitingBefore = waiting.draftIds(login.id)
        waiting.drafts?.flush(login.id)
        val draftsFlushed =
            older == null && waitingBefore.isNotEmpty() &&
                (waitingBefore - waiting.draftIds(login.id)).isNotEmpty()
        val listingsOf: ListingsOf = { folders ->
            val requested = scope.listingQueries(folders, login.id, query, conditions)
            if (draftsFlushed) {
                (requested + DRAFTS_SCOPE.listingQueries(folders, login.id, MailQuery(), emptyList()))
                    .distinctBy { it.key }
            } else {
                requested
            }
        }
        waiting.changes.syncing(login.id) {
            if (older == null) lists.refresh(listingsOf) else lists.more(older, listingsOf)
        }
    }

    private companion object {
        val DRAFTS_SCOPE = MailScope.Role(MailboxRole.Drafts)
    }
}

private suspend fun WaitingMail.draftIds(loginId: String): Set<String> = draftsOf(loginId).map { it.id }.toSet()
