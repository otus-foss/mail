package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.threadKey
import com.otusfoss.mail.core.text.TYPING_PAUSE_MILLIS
import com.otusfoss.mail.feature.inbox.domain.FoundMail
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.InboxStorage
import com.otusfoss.mail.feature.inbox.domain.InboxStorageException
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.domain.meets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The list a [FeedSearch] adds to. Each call counts only while its `isCurrent` holds. */
internal interface SearchedList {
    /** Adds the rows of [snapshot], and says whether it did. */
    suspend fun showFound(
        snapshot: InboxSnapshot,
        isCurrent: () -> Boolean,
    ): Boolean

    suspend fun resolveAvatars(
        found: List<MailMessage>,
        isCurrent: () -> Boolean,
    )

    fun storageFailed(storage: InboxStorage)
}

/**
 * The server's half of a feed's search. While the device matches the mail in [list] on every
 * keystroke, this asks [source] for all of it, [TYPING_PAUSE_MILLIS] after the last one, and adds
 * what it finds. A new question replaces the one still running.
 */
internal class FeedSearch(
    private val source: MailSource,
    private val scope: CoroutineScope,
    private val list: SearchedList,
    own: InboxSearch? = null,
) {
    /** What is searched for, the page's [own] search at first; null while the feed only shows a list. */
    var asked by mutableStateOf(own)
        private set

    /** The server's last answer; see [FoundMail.appliesTo]. */
    var found by mutableStateOf<FoundMail?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var hasMore by mutableStateOf(false)
        private set
    private var limit = PAGE
    private var autoPages = 0
    private var request = 0
    private var job: Job? = null

    /** The list this search made whole, which shows in pages again once the search moves on. */
    private var whole: Pair<MailScope, MailQuery>? = null

    /** Asks for [search] in [mailScope], again from its first page, once typing pauses. */
    fun find(
        search: InboxSearch,
        mailScope: MailScope,
        query: MailQuery,
    ) {
        asked = search
        showPaged()
        // What the device matches must not depend on how far the list has scrolled.
        source.showWhole(mailScope, query)
        whole = mailScope to query
        limit = PAGE
        autoPages = 0
        loading = true
        loadingMore = false
        run(mailScope, query, pause = TYPING_PAUSE_MILLIS)
    }

    /** Asks for a page more of the same search. Does nothing while an answer is on its way. */
    fun more(
        mailScope: MailScope,
        query: MailQuery,
    ) {
        if (!hasMore || loading || loadingMore) return
        limit += PAGE
        loadingMore = true
        run(mailScope, query, pause = 0)
    }

    /** Drops the last answer, whose rows a new scope or filter no longer keeps. */
    fun forget() {
        found = null
        hasMore = false
    }

    fun stop() {
        request++
        job?.cancel()
        forget()
        asked = null
        loading = false
        loadingMore = false
        showPaged()
    }

    private fun showPaged() {
        whole?.let { (scope, query) -> source.showWhole(scope, query, on = false) }
        whole = null
    }

    private fun run(
        mailScope: MailScope,
        query: MailQuery,
        pause: Long,
    ) {
        val search = asked ?: return
        val number = ++request
        val isCurrent = { number == request }
        job?.cancel()
        job =
            scope.launch {
                val rows =
                    try {
                        delay(pause)
                        val snapshot = source.search(mailScope, query, search, limit)
                        if (!list.showFound(snapshot, isCurrent)) return@launch
                        found = snapshot.found(search)
                        hasMore = snapshot.hasMore
                        snapshot.messages
                    } catch (expected: InboxStorageException) {
                        if (isCurrent()) list.storageFailed(expected.storage)
                        emptyList()
                    } finally {
                        if (isCurrent()) {
                            loading = false
                            loadingMore = false
                        }
                    }
                // The device drops most rows of such a page, so a few more load before the user scrolls.
                if (rows.isNotEmpty() && query.filters.clientOnly && autoPages < MAX_AUTO_PAGES) {
                    autoPages++
                    more(mailScope, query)
                }
                list.resolveAvatars(rows, isCurrent)
            }
    }

    /** What this answer to [search] found, and while an account is missing from it, what the last one did. */
    private fun InboxSnapshot.found(search: InboxSearch): FoundMail {
        val before = found?.takeIf { unavailable.isNotEmpty() && it.search == search }
        return FoundMail(search, messages.map { it.threadKey }.toSet() + before?.threads.orEmpty())
    }

    private companion object {
        /** Conversations of each account in a page, as many as a list's. */
        const val PAGE = 50
    }
}

/**
 * These rows, and those of [others] whose conversation none of these shows. A row that fails [search]
 * gives way to the one of [others] that meets it. The list shows a conversation by its newest email,
 * which can be from somebody else than the one searched for.
 */
internal fun List<MailMessage>.withOthers(
    others: List<MailMessage>,
    search: InboxSearch?,
): List<MailMessage> {
    val shown = map { it.threadKey }.toSet()
    val meeting = search?.let { asked -> others.filter { it.meets(asked) }.associateBy { it.threadKey } }.orEmpty()
    return map { row -> meeting[row.threadKey].takeUnless { search == null || row.meets(search) } ?: row } +
        others.filterNot { it.threadKey in shown }
}
