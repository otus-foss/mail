package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.dates.data.AheadReach
import com.otusfoss.mail.core.dates.data.DateFiles
import com.otusfoss.mail.core.dates.data.DateRecords
import com.otusfoss.mail.core.dates.data.DatesAhead
import com.otusfoss.mail.core.dates.data.JmapCalendarFiles
import com.otusfoss.mail.core.dates.data.JmapDateCalendar
import com.otusfoss.mail.core.dates.data.MailDateReader
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.dates.presentation.ReadRecords
import com.otusfoss.mail.core.dates.presentation.add
import com.otusfoss.mail.core.dates.presentation.datesFrom
import com.otusfoss.mail.core.dates.presentation.events
import com.otusfoss.mail.core.dates.presentation.prepare
import com.otusfoss.mail.core.dates.presentation.withEventOn
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.domain.BodyPrefetch
import com.otusfoss.mail.core.messages.domain.allows
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.data.ListDates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps [kept], the dates in mail, in step with the bodies on the device. While Find dates in mail
 * is off it reads and saves nothing. [kept] changes on [main] only. One for the process; see
 * docs/dates.md.
 */
class DateServices internal constructor(
    private val connections: JmapConnections,
    private val cache: MailCache,
    private val sites: ServerSites,
    mailboxes: Mailboxes,
    stores: MailDeviceStores,
    private val host: MailPlatform,
    private val main: CoroutineContext,
) : LoginLifecycle {
    /** The dates in mail, for every screen. */
    val kept = MailDates(stores.dates, ::enabled)

    /** What the user waits for now, which reading ahead stays out of the way of. */
    internal val foreground = Foreground()

    /** The dates as a list's source reads them. */
    internal val lists: ListDates =
        object : ListDates {
            override fun withEventOn(days: ClosedRange<LocalDate>) = kept.withEventOn(days)

            override fun withDateFrom(day: LocalDate) = kept.datesFrom(day).keys

            override fun dates(mail: MessageKey) = kept[mail]

            override fun events(mail: MessageKey) = kept.events(mail)

            override fun speaksFor(mail: MessageKey) = kept.speaksFor(mail)

            override fun putAway(mail: MessageKey) = kept.decisions[mail]?.awayUntil

            override fun changed(mail: MessageKey) =
                kept.decisions[mail]?.let { it.dates != null && it.awayUntil == null } == true

            override suspend fun load() = this@DateServices.load()

            /** The record and body go too, or the next run would read the mail again. */
            override suspend fun gone(mails: Set<MessageKey>) {
                if (mails.isEmpty()) return
                withContext(main) { kept.drop(mails) }
                mails.groupBy({ it.loginId }, { it.emailId }).forEach { (loginId, ids) ->
                    whileAccountStays {
                        cache.withAccount(loginId) { account -> account.forget(loginId, ids) }
                    }
                }
            }
        }

    /** Which of them are in the calendar, for every screen. */
    val events =
        DateEvents(
            kept,
            JmapDateCalendar(connections).watched(foreground),
            CoroutineScope(SupervisorJob() + main),
            host.calendar,
        )

    private val records =
        DateRecords(cache, MailDateReader(trackForwards = host.trackForwards), sites, { id ->
            connections.savedLoginsOrNull()?.firstOrNull { it.id == id }
        })
    internal val files = DateFiles(records, JmapCalendarFiles(connections), ::enabled, ::hand)
    private val loading = Mutex()

    internal val ahead =
        DatesAhead(
            connections,
            cache,
            mailboxes,
            sites,
            host::aheadReach,
            ::bodiesSaved,
            host.trackForwards,
        )

    /** The logins whose saved records were shown; [loaded] once every saved login is among them. */
    private val shown = mutableSetOf<String>()
    private var loaded = false

    /** Whether anything went to [kept], which a removal then has to take back on [main]. */
    @Volatile
    private var handedOver = false

    /** Shows the records saved before. It does so once per process, and a caller waits until it is done. */
    suspend fun load() {
        if (!enabled()) return
        loading.withLock { if (!loaded) loaded = showTheRest() }
    }

    /** Reads [emails], whose bodies were just saved in [account] or fetched to be read ahead. */
    internal suspend fun bodiesSaved(
        account: MailCache,
        loginId: String,
        emails: List<EmailObject>,
    ) {
        if (!enabled()) return
        // The saved records go in first, so they never replace what is read now.
        load()
        whileAccountStays {
            val made = records.read(account, loginId, emails) { hand(loginId, it) }
            files.read(loginId, made.filterValues { it.awaitsFile }.keys)
        }
    }

    /** Reads every body on the device that this version of the finder has not read. */
    suspend fun readMissing() {
        if (!enabled()) return
        load()
        connections.savedLoginsOrNull().orEmpty().forEach { login ->
            whileAccountStays { records.readMissing(login.id) { hand(login.id, it) } }
        }
        // What was just read can name files. Nothing is asked before the first list loaded.
        if (foreground.activity.value.listsLoaded > 0) files.retry()
    }

    /** New credentials end a load of this login under way, so its records are shown again. */
    override suspend fun connected(loginId: String) {
        if (!enabled()) return
        loading.withLock {
            if (loaded) {
                showSaved(loginId)
                loaded = loginId in shown
            }
        }
    }

    /** Forgets on [main], where the user's corrections are written, so that none made meanwhile is lost. */
    override suspend fun removing(loginId: String) {
        files.forget(loginId)
        if (!handedOver && loginId !in kept.logins) return
        withContext(main) {
            kept.forget(loginId)
            events.forget(loginId)
        }
    }

    /** A read under way can have handed records over since [removing]. */
    override suspend fun removed(loginId: String) = removing(loginId)

    private fun enabled() = host.readBehavior().findDates

    /**
     * Shows each saved login not shown yet, and tells whether all are now. What cannot be read now,
     * as the logins before the first unlock, is tried again by the next call.
     */
    private suspend fun showTheRest(): Boolean {
        val logins = connections.savedLoginsOrNull()?.map { it.id } ?: return false
        logins.filterNot { it in shown }.forEach { showSaved(it) }
        return shown.containsAll(logins)
    }

    private suspend fun showSaved(loginId: String) =
        whileAccountStays {
            cache.withAccount(loginId) {
                records.saved(loginId)?.let {
                    hand(loginId, it)
                    shown += loginId
                }
            }
        }

    /** Call it while the account is held, so that a removal cancels it. */
    private suspend fun hand(
        loginId: String,
        records: Map<String, DateRecord>,
    ) {
        files.note(loginId, records)
        if (records.isEmpty()) return
        handedOver = true
        // Grouping thousands of records takes a while, so it happens before the main thread takes them.
        val addition = withContext(Dispatchers.Default) { kept.prepare(ReadRecords(loginId, records)) }
        withContext(main) { kept.add(addition) }
    }
}

/**
 * Reads new mail for its dates while the app is [shown], after each list load, as far as Download
 * mail ahead allows, and asks again about calendar files still waiting. It never returns.
 */
internal suspend fun DateServices.readAhead(shown: Flow<Boolean>) =
    foreground.whenQuiet(shown, QUIET_TIME) {
        withContext(Dispatchers.Default) {
            ahead.pass()
            files.retry()
        }
    }

/** How long nothing the user waits for must have run before mail is read ahead. */
private val QUIET_TIME = 2.seconds

/** What Download mail ahead and the network allow to be read ahead; nothing while the switch is off. */
private fun MailPlatform.aheadReach(): AheadReach {
    val read = readBehavior()
    return when {
        !read.findDates || !read.prefetch.allows(network) -> AheadReach.Nothing
        BodyPrefetch.Unmetered.allows(network) -> AheadReach.Everything
        else -> AheadReach.NewMail
    }
}

private suspend fun MailCache.forget(
    loginId: String,
    ids: List<String>,
) = try {
    write(loginId) {
        remove(CacheKind.Dates, ids)
        remove(CacheKind.Body, ids)
    }
} catch (expected: CacheStorageException) {
    // The next load finds them gone again.
}

private suspend fun JmapConnections.savedLoginsOrNull(): List<JmapLogin>? =
    try {
        savedLogins()
    } catch (_: LoginStoreException) {
        null
    }

/** Runs [work] for one account, whose removal cancels the work without ending the caller's. */
private suspend fun whileAccountStays(work: suspend () -> Unit) {
    try {
        work()
    } catch (expected: CancellationException) {
        currentCoroutineContext().ensureActive()
    }
}
