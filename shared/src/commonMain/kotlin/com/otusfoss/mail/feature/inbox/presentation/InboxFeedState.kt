package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.avatar.AvatarOptions
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.avatarOptions
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.presentation.EditObserver
import com.otusfoss.mail.core.messages.presentation.EditedList
import com.otusfoss.mail.core.messages.presentation.empty
import com.otusfoss.mail.feature.inbox.domain.FoundMail
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.InboxStorage
import com.otusfoss.mail.feature.inbox.domain.InboxStorageException
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Loaded messages of the unified inbox or one folder, or of the mailboxes a search or a folder pill shows in their
 * place. A refresh or a next page replaces any load still in flight. Each load looks up avatars with the
 * [avatarOptions] of that moment, so a changed setting applies on the next one. A page opened again starts with the
 * list [RecentLists] kept of it. A page with an [ownSearch], such as a saved view's text, loads its list too, while the
 * server searches all of its mail. [avatarFiles] is where saved avatars are read.
 */
class InboxFeedState(
    private val source: MailSource,
    private val scope: CoroutineScope,
    avatars: AvatarService? = null,
    private val avatarOptions: () -> AvatarOptions = { avatarOptions(websiteIcons = true) },
    defaultScope: MailScope = MailScope.Inbox,
    private val dates: () -> DateFormatter = { DateFormatter() },
    networkReturns: StateFlow<Int>? = null,
    recent: RecentLists = RecentLists(),
    private val ownSearch: InboxSearch? = null,
    avatarFiles: CoroutineContext = EmptyCoroutineContext,
) : EditedList {
    /**
     * The page's own messages, such as the inbox with Spam and Trash as the user chose. A new one
     * loads at once while the page shows its own messages, not while a search shows others.
     */
    var defaultScope = defaultScope
        set(scope) {
            val showingOwn = mailScope == field
            field = scope
            if (showingOwn) show(null, search.asked)
        }

    /**
     * The applied filters, which the server runs; a new value loads again from the start. A list
     * shown moments ago comes back at once, and otherwise the shown rows that match stay. Without
     * any the list stays until the device's matches replace it, so a filter never blanks it first.
     */
    var query: MailQuery = MailQuery()
        set(value) {
            if (value == field) return
            val narrowed =
                if (value.filters.canNarrow(field.filters)) source.narrowed(messages, value).orEmpty() else emptyList()
            field = value
            autoPages = 0
            rows.startList(poolIsOld = true)
            search.forget()
            val shown = rows.recent.of(mailScope, value).takeIf { lists }
            rows.carry(shown ?: narrowed.ifEmpty { null })
            refresh(cachedFirst = shown == null)
        }

    /** What the list loads: the page's own messages, or what a search or folder pill shows in their place. */
    override var mailScope by mutableStateOf(defaultScope)
        private set

    /** Whether the list shows the page's own messages, not a search's, a folder pill's, or a filter's. */
    val showsOwnMail: Boolean
        get() = mailScope == defaultScope && query == MailQuery() && lists

    internal val rows =
        FeedRows({ mailScope }, { request }, recent).apply { messages = recent.of(defaultScope, query).orEmpty() }
    override val messages: List<MailMessage> get() = rows.messages
    private var listLoading by mutableStateOf(false)
    val loading: Boolean get() = listLoading || search.loading

    /** Whether older messages remain on the server, which [loadMore] loads. */
    val hasMore: Boolean get() = search.hasMore || (lists && listHasMore)
    private var listHasMore by mutableStateOf(false)
    val loadingMore: Boolean get() = listLoadingMore || search.loadingMore
    private var listLoadingMore by mutableStateOf(false)
    private val notices = FeedNotice(dates)

    /** Shown when some accounts could not be loaded; messages from the others remain. */
    val notice: String? get() = notices.shown
    private val nextPage = NextPage(source, networkReturns)
    private var job: Job? = null
    private var request = 0
    private var autoPages = 0
    private val avatars = FeedAvatars(avatars, avatarFiles)
    val place = ListPlace { messages }
    private val search = FeedSearch(source, scope, SearchPool(), ownSearch)

    /** Whether the feed loads the list of what it shows: always, but for a search the user typed. */
    private val lists: Boolean get() = (mailScope to search.asked).isListed

    private val Pair<MailScope, InboxSearch?>.isListed get() = second == null || this == defaultScope to ownSearch

    /** What the server found for the search the feed shows; null until it answers. */
    val found: FoundMail? get() = search.found

    /** Keeps an action failure visible through the current load, until the next refresh by the user. */
    override fun report(text: String) = notices.report(text)

    override val failures: Flow<String> get() = notices.failures

    /** Shows edits in this list before the server saves them. */
    internal val edits: EditObserver = FeedEdits(rows, onMoved = { refresh(keepReport = true) }) { mailScope }

    /**
     * Loads [scope] in place of the page's own messages, or returns to them when it is null. The
     * previous scope's messages leave at once, so they never show under the new one. The new
     * scope's list shows at once when it was shown moments ago.
     *
     * A [search] matches the mail the device has of the scope, which never waits, while the server looks
     * through all of it; see [FeedSearch]. It starts with the mail already shown, of which a search of all
     * mail leaves out Spam and Trash. One the last answer does not fit reads the device's copy again.
     */
    fun show(
        scope: MailScope?,
        search: InboxSearch? = null,
    ) {
        val next = scope ?: defaultScope
        val asked = this.search.asked
        if (next == mailScope && (asked == null) == (search == null)) {
            val changed = search?.takeIf { it != asked } ?: return
            val fits = (next to changed).isListed || found?.appliesTo(changed) != false
            if (fits) this.search.find(changed, next, query) else load(changed, cachedFirst = true)
            return
        }
        val listed = (next to search).isListed
        val covered = if (listed) emptyList() else rows.coveredBy(next)
        mailScope = next
        autoPages = 0
        rows.startList(poolIsOld = false)
        this.search.stop()
        val shown = if (listed) rows.recent.of(next, query) else null
        rows.messages = shown ?: covered
        load(search, cachedFirst = shown == null)
    }

    /**
     * Loads the scope's messages from the server again, with as many pages as are shown. With
     * [cachedFirst], as for a list left empty by a new scope or a new query, it first shows what
     * the device kept, while [loading] stays true, unless the server answers first. With
     * [keepReport], as for a reload after a change on the server, a reported failure stays. With
     * [recentStale], as after a reminder changed which mail the lists hold, no list shown moments
     * ago comes back as it was. A search reads the device's copy and asks the server again.
     */
    override fun refresh() = refresh(cachedFirst = messages.isEmpty())

    fun refresh(
        cachedFirst: Boolean = messages.isEmpty(),
        keepReport: Boolean = false,
        recentStale: Boolean = false,
    ) {
        if (recentStale) rows.recent.clear()
        if (!keepReport) notices.forgetReport()
        rows.poolIsOld = true
        load(search.asked, cachedFirst)
    }

    private fun load(
        search: InboxSearch?,
        cachedFirst: Boolean,
    ) {
        listLoading = true
        listLoadingMore = false
        notices.show(null)
        if (search != null) this.search.find(search, mailScope, query)
        start(onEnd = { listLoading = false }) { load ->
            if (lists) {
                if (cachedFirst || rows.recent.isOutdated(load.scope, load.query)) {
                    place.showFirst(this) { showCached(load) }
                }
                source.messages(load.scope, load.query)
            } else {
                showCached(load)
                null
            }
        }
    }

    /** Loads more of what the server finds, then the next page of each mailbox that has more. */
    fun loadMore() = if (lists && !search.hasMore) listMore() else search.more(mailScope, query)

    /** Does nothing while a load of the same rows runs, but ends the wait of a next page; see [NextPage]. */
    private fun listMore() {
        if (listLoadingMore) nextPage.askNow()
        if (!listHasMore || listLoading || listLoadingMore) return
        listLoadingMore = true
        start(onEnd = { listLoadingMore = false }) { nextPage.load(it, messages.size) }
    }

    /** Replaces any running load with [fetch], which gives null when it shows its own. [onEnd] runs unless replaced. */
    private fun start(
        onEnd: () -> Unit,
        fetch: suspend CoroutineScope.(FeedLoad) -> InboxSnapshot?,
    ) {
        val load = FeedLoad(++request, mailScope, query, avatarOptions())
        job?.cancel()
        job =
            scope.launch {
                try {
                    fetch(this, load)?.let { publish(load, it) }
                } catch (expected: InboxStorageException) {
                    if (load.number == request) notices.show(expected.storage.notice)
                } finally {
                    if (load.number == request) onEnd()
                }
                // A failed page stops the pages loading on their own, and the next load resolves avatars.
                if (load.number == request && load.served && continuesOnItsOwn) {
                    autoPages++
                    listMore()
                }
                if (load.number == request) {
                    avatars.resolve(messages, load.options, { load.number == request }) { edit ->
                        rows.messages = messages.map(edit)
                    }
                }
            }
    }

    /** A list the device narrows shows few rows a page, so [MAX_AUTO_PAGES] more load on their own, then on scroll. */
    private val continuesOnItsOwn get() = query.filters.clientOnly && autoPages < MAX_AUTO_PAGES

    private suspend fun showCached(load: FeedLoad) {
        try {
            publish(load, place.cached(source, load.scope, load.query), fromServer = false)
        } catch (expected: InboxStorageException) {
            // The server load reports it.
        }
    }

    /**
     * Shows [snapshot] while [load] is the newest load, and only until its server result shows, so
     * a slow read of the device's copy cannot replace newer mail.
     */
    private suspend fun publish(
        load: FeedLoad,
        snapshot: InboxSnapshot,
        fromServer: Boolean = true,
    ) {
        val incoming = avatars.restored(snapshot.messages, messages, load.options)
        if (load.number != request || load.served) return
        val partial = fromServer && snapshot.hasMore && load.query.filters.activeCount > 0
        if (lists) rows.showList(incoming, load, found, partial) else rows.showPool(incoming, load, found, search.asked)
        listHasMore = snapshot.hasMore
        avatars.shown(load.options)
        if (fromServer) {
            load.served = true
            place.restored = null
            notices.show(snapshot)
        }
    }

    /** Takes what a search finds into [messages], so rows open, change, and move like listed ones. */
    private inner class SearchPool : SearchedList {
        override suspend fun showFound(
            snapshot: InboxSnapshot,
            isCurrent: () -> Boolean,
        ): Boolean {
            val incoming = avatars.restored(snapshot.messages, messages, avatarOptions())
            if (!isCurrent()) return false
            rows.messages =
                when {
                    !lists -> rows.kept(found)
                    snapshot.unavailable.isEmpty() -> rows.listed
                    else -> messages
                }.withOthers(rows.pending.publish(incoming, request, mailScope), search.asked)
            // The page's own list names an account it cannot reach, and is no shorter without the search.
            if (!lists) notices.show(snapshot)
            return true
        }

        override suspend fun resolveAvatars(
            found: List<MailMessage>,
            isCurrent: () -> Boolean,
        ) = avatars.resolve(found, avatarOptions(), isCurrent) { edit -> rows.messages = messages.map(edit) }

        override fun storageFailed(storage: InboxStorage) = notices.show(storage.notice)
    }
}
