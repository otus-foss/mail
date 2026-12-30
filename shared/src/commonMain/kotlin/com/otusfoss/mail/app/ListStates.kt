package com.otusfoss.mail.app

import androidx.compose.runtime.snapshotFlow
import com.otusfoss.core.avatar.AvatarOptions
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.core.dates.presentation.foundChangesFrom
import com.otusfoss.mail.core.dates.presentation.rowChoices
import com.otusfoss.mail.core.mailbox.folderTree
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.domain.MailboxScope
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.accountId
import com.otusfoss.mail.core.messages.domain.messageFoldersById
import com.otusfoss.mail.core.messages.domain.prefetch
import com.otusfoss.mail.core.messages.presentation.MailEdits
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.MessageMarking
import com.otusfoss.mail.core.messages.presentation.MessageMoves
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.folders.presentation.mayMark
import com.otusfoss.mail.feature.inbox.data.DatedMailSource
import com.otusfoss.mail.feature.inbox.data.RemindedMailSource
import com.otusfoss.mail.feature.inbox.data.RemindersSource
import com.otusfoss.mail.feature.inbox.data.RepliedMailSource
import com.otusfoss.mail.feature.inbox.data.UpcomingSource
import com.otusfoss.mail.feature.inbox.data.remindersScope
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.presentation.FilterLookups
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.RecentLists
import com.otusfoss.mail.feature.inbox.presentation.RowFindings
import com.otusfoss.mail.feature.inbox.presentation.mailScope
import com.otusfoss.mail.feature.inbox.presentation.prepared
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The Inbox's feed and every list page's feeds, the actions on their messages, and the filters
 * each page keeps. Feeds show [edits] and load avatars as the [behavior] says; [mailScope] is whose
 * mail the pages show. One per [MailStates].
 */
internal class ListStates(
    private val services: MailServices,
    scope: CoroutineScope,
    private val behavior: MailBehaviorState,
    private val edits: MailEdits,
    private val folders: FolderStates,
    private val dates: () -> DateFormatter,
    mailScope: () -> MailScopeChoice,
) {
    /** The lists shown last, on any page, so opening a page again shows its mail at once. */
    private val recent = RecentLists()

    /** The codes and parcels of the rows of every page. */
    val findings = RowFindings(services.trackForwards)

    private val inboxScope get() =
        behavior.behavior.list.inbox
            .mailScope()

    /** The feeds of the list pages open now, besides the Inbox's [feed]. */
    private val pageFeeds = mutableSetOf<InboxFeedState>()

    /** What the list pages load, the Reminders and Upcoming pages among them. */
    private val pageMail =
        UpcomingSource(
            RemindersSource(services.dated(services.mail) { null }, services.reminders.kept),
            services.dates.lists,
            services::messageFolders,
            today = { services.clock.today },
        )

    val reminders = ReminderStates(services, edits, dates, folders) { behavior.behavior.list.inbox }

    private val putAway = PutAway(services, reminders, edits) { behavior.behavior.list.inbox }

    val feed =
        feedIn(
            RemindedMailSource(services.inbox { inboxScope }, services.reminders.kept) { inboxScope },
            inboxScope,
            scope,
        )

    init {
        scope.launch { prefetch(feed) }
        scope.launch {
            services.reminders.kept.all
                .filterNotNull()
                .drop(1)
                .collect {
                    reread(feed)
                    pageFeeds.filter { it.defaultScope == remindersScope }.forEach(::reread)
                }
        }
        scope.launch {
            // A date the user changes or removes moves its row at once. Midnight does not.
            snapshotFlow { services.dates.kept.rowChoices to behavior.behavior.read.findDates }
                .drop(1)
                .collect {
                    reread(feed)
                    pageFeeds.filter { it.defaultScope == MailScope.Upcoming }.forEach(::reread)
                }
        }
    }

    val pageFilters = PageFilters()

    val filterLookups =
        FilterLookups(
            pageMail.watched(services.dates.foreground),
            services.people.watched(services.dates.foreground),
        ) { mailScope().accountId?.let(::setOf) }

    private val marking = MessageMarking(edits)

    /**
     * The mail of [mailScope], loaded in [pageScope], so leaving a folder page stops its loads and
     * avatar lookups. It shows edits and reloads with [refreshPages] until then. Avatars share the
     * inbox's cache. The server looks for [ownSearch] in it too.
     */
    fun feedOf(
        mailScope: MailScope,
        pageScope: CoroutineScope,
        ownSearch: InboxSearch? = null,
    ): InboxFeedState = feedIn(pageMail, mailScope, pageScope, ownSearch).also { feed -> opened(feed, pageScope) }

    private fun feedIn(
        source: MailSource,
        mailScope: MailScope,
        scope: CoroutineScope,
        ownSearch: InboxSearch? = null,
    ): InboxFeedState {
        val feed =
            InboxFeedState(
                source.watched(services.dates.foreground).prepared(findings),
                scope,
                services.avatars,
                behavior::avatarOptions,
                mailScope,
                dates,
                recent,
                ownSearch,
            )
        val stop = edits.observe(feed.edits)
        scope.coroutineContext.job.invokeOnCompletion { stop() }
        return feed
    }

    /**
     * Brings the bodies of [feed]'s first rows to the device as it shows them, where the setting
     * and the network allow, so they open without a download and offline. The Inbox and every
     * opened list page do. Rows must hold still for [PREFETCH_DELAY] first, so a run of edits
     * fetches once. Only the page's own mail counts, not what a search or a filter shows in its
     * place.
     */
    private suspend fun prefetch(feed: InboxFeedState) {
        snapshotFlow {
            feed.messages
                .take(PREFETCH_ROWS)
                .takeIf { feed.showsOwnMail }
                .orEmpty()
        }.distinctUntilChangedBy { rows -> rows.map { it.id } }
            .collectLatest { rows ->
                if (rows.isEmpty()) return@collectLatest
                delay(PREFETCH_DELAY)
                services.dates.foreground.during {
                    val setting = behavior.behavior.read.prefetch
                    withContext(CpuScheduler.shared.on(WorkPriority.Low)) {
                        services.bodies.prefetch(rows, setting, services.network)
                    }
                }
            }
    }

    /** Loads [feed] again after a reminder or a date changed which mail it holds, the device's copy first. */
    private fun reread(feed: InboxFeedState) = feed.refresh(cachedFirst = true, keepReport = true, recentStale = true)

    private fun opened(
        feed: InboxFeedState,
        pageScope: CoroutineScope,
    ) {
        pageFeeds += feed
        pageScope.coroutineContext.job.invokeOnCompletion { pageFeeds -= feed }
        pageScope.launch { prefetch(feed) }
        if (feed.defaultScope == MailScope.Upcoming) pageScope.launch { services.followFoundDates { reread(feed) } }
    }

    /** Loads the open list pages again, apart from the Inbox; [keepReport] keeps a failed action's notice. */
    fun refreshPages(keepReport: Boolean = false) = pageFeeds.toList().forEach { it.refresh(keepReport = keepReport) }

    /**
     * Loads the Inbox and every open list page again, as when what their rows show changed. The
     * lists kept of closed pages go, since they may hold mail of a removed account.
     */
    fun refreshAll() {
        recent.clear()
        findings.clear()
        feed.refresh()
        refreshPages()
    }

    /** The email [mail] as a row of its own, from the device or else the server; null when neither gives it. */
    suspend fun email(mail: MessageKey): MailMessage? =
        listOf(true, false).firstNotNullOfOrNull { cached ->
            services.mail
                .rowsOf(setOf(mail), cached)
                .messages
                .firstOrNull { it.emailId == mail.emailId }
        }

    /** Every account's folders in folder order, once each by role or name, for search to choose from. */
    fun searchMailboxes(): List<MailboxScope> =
        folders.all.accounts
            .flatMap { account -> account.folderTree().map { it.folder } }
            .map { MailboxScope(null, it.role?.title ?: it.mailboxName, it.role) }
            .distinct()

    /** Moves, marks, and rules for messages shown by [feed]. */
    fun messageActions(feed: InboxFeedState): MessageActions =
        MessageActions(
            moves =
                MessageMoves(
                    targets = folders.filing::moveTargets,
                    listed = folders.filing::listedTargets,
                    onMove = { message, target -> folders.filing.move(feed, message, target) },
                    suggested = folders.filing::suggestedTarget,
                    futureSorting = { folders.sorting.futureSorting(it, feed) },
                    label = { message, target -> folders.filing.label(feed, message, target) },
                ),
            marks = marking.marks(feed, folders.all::mayMark),
            ruleForSender = folders.senderRules::start,
            readLater = { message ->
                folders.filing
                    .readLater(feed, message)
                    ?.takeIf { behavior.behavior.readLater }
                    ?.let(putAway::readLater)
            },
            saved = { behavior.behavior.actions },
            markReadOnOpen = { behavior.behavior.read.markReadOnOpen },
            cleanup = folders.cleaning.cleanup(feed),
            reminders = reminders.actions { feed.messages },
            putAway = { putAway.archive(feed, it) },
        )
}

/** The rows of [mail] with the dates loaded first, and the tickets on top of [ownScope]'s own list. */
private fun MailServices.dated(
    mail: MailSource,
    ownScope: () -> MailScope?,
): MailSource = DatedMailSource(mail, dates.lists, ::messageFolders, today = { clock.today }, ownScope)

/** The Inbox's mail, with the tickets and then the new replies on top of [ownScope]'s own list. */
private fun MailServices.inbox(ownScope: () -> MailScope): MailSource =
    RepliedMailSource(
        dated(mail, ownScope),
        own = { accounts.addressesWith(it) },
        now = { clock.now },
        zone = { clock.deviceZone },
        ownScope,
    )

/** [loginId]'s folders by id, as the device kept them. */
private suspend fun MailServices.messageFolders(loginId: String): Map<String, MessageFolder> =
    mailboxes.cached(loginId).messageFoldersById()

/**
 * Runs [reload] once the dates found in mail have held still for [FOUND_QUIET], so that reading
 * mail ahead does not load the Upcoming page for every mail.
 */
private suspend fun MailServices.followFoundDates(reload: () -> Unit) {
    // Read once: midnight loads nothing.
    dates.kept.foundChangesFrom(clock.today).collectLatest {
        delay(FOUND_QUIET)
        reload()
    }
}

/** How many of the Inbox's first rows have their bodies fetched ahead; the bodies' own limit is the same. */
private const val PREFETCH_ROWS = 20

/** How long the dates found in mail hold still before the Upcoming page loads again. */
private val FOUND_QUIET = 1.seconds

/** How long the Inbox's first rows hold still before their bodies are fetched. */
private val PREFETCH_DELAY = 400.milliseconds
