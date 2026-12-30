package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.datemodel.presentation.DateModelKeeper
import com.otusfoss.mail.core.dates.data.AheadReach
import com.otusfoss.mail.core.dates.data.DateFiles
import com.otusfoss.mail.core.dates.data.DateRecords
import com.otusfoss.mail.core.dates.data.DatesAhead
import com.otusfoss.mail.core.dates.data.JmapCalendarFiles
import com.otusfoss.mail.core.dates.data.JmapDateCalendar
import com.otusfoss.mail.core.dates.data.MailDateReader
import com.otusfoss.mail.core.dates.domain.DateJudge
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.UNJUDGED
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.domain.BodyPrefetch
import com.otusfoss.mail.core.messages.domain.allows
import com.otusfoss.mail.feature.inbox.data.ListDates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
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
    internal val main: CoroutineContext,
) : LoginLifecycle {
    /** The dates in mail, for every screen. */
    val kept = MailDates(stores.dates, ::enabled)

    /** The optional model that finds more of them. */
    val model = DateModelKeeper(stores.dateModel, host.network, CoroutineScope(SupervisorJob() + main))

    /** What the user waits for now, which reading ahead stays out of the way of. */
    internal val foreground = Foreground()

    /** The dates as a list's source reads them. */
    internal val lists: ListDates = KeptListDates(kept, cache, main, ::load)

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
    internal val files: DateFiles =
        DateFiles(records, JmapCalendarFiles(connections), ::enabled, { id, read -> showing.show(id, read) })
    private val showing: ShownDates =
        ShownDates(kept, cache, records, files, main, { host.readBehavior().dateModel }) {
            connections.savedLoginsOrNull()?.map { it.id }
        }

    internal val ahead =
        DatesAhead(
            connections,
            cache,
            mailboxes,
            sites,
            host::aheadReach,
            keep = { account, loginId, emails -> bodiesSaved(account, loginId, emails, model.judge()) },
            host.trackForwards,
            judge = model::version,
        )

    /** Whether a mail on the device may have days that no judge has seen yet. */
    @Volatile
    private var leftOpen = true

    /** Shows the records saved before. A caller waits until it is done. */
    suspend fun load() {
        if (enabled()) showing.load()
    }

    /**
     * Reads [emails], whose bodies were just saved in [account]. While the user may be waiting for one
     * of them there is no [judge], and the days the finder leaves open wait for a quiet moment.
     */
    internal suspend fun bodiesSaved(
        account: MailCache,
        loginId: String,
        emails: List<EmailObject>,
        judge: DateJudge? = null,
    ) {
        if (!enabled()) return
        // The saved records go in first, so they never replace what is read now.
        load()
        whileAccountStays {
            val made = records.read(account, loginId, emails, judge) { show(loginId, it) }
            files.read(loginId, made.filterValues { it.awaitsFile }.keys)
        }
    }

    /**
     * Has the date model, once it is ready, judge the days in the mail on the device that the finder left
     * open. A mail the user opened can be among it, so it waits for the next list: else a date would
     * appear over the text they read.
     */
    internal suspend fun judgeLeftOpen() {
        if (!leftOpen || !enabled() || foreground.activity.value.mayBeReading) return
        val judge = model.judge() ?: return
        leftOpen = false
        var done = false
        try {
            done = readBodies(judge)
        } finally {
            if (!done) leftOpen = true
        }
    }

    /** Reads every body on the device that this version of the finder has not read. */
    suspend fun readMissing() {
        if (!enabled()) return
        load()
        readBodies(judge = null)
        // What was just read can name files. Nothing is asked before the first list loaded.
        if (foreground.activity.value.listsLoaded > 0) files.retry()
    }

    /** Whether every body of every login was read; not when the logins or the cache cannot be read now. */
    private suspend fun readBodies(judge: DateJudge?): Boolean =
        connections
            .savedLoginsOrNull()
            ?.map { login ->
                var done = false
                whileAccountStays { done = records.readMissing(login.id, judge) { show(login.id, it) } }
                done
            }?.all { it } == true

    private suspend fun show(
        loginId: String,
        read: Map<String, DateRecord>,
    ) {
        if (read.values.any { it.judge == UNJUDGED }) leftOpen = true
        showing.show(loginId, read)
    }

    /** New credentials end a load of this login under way, so its records are shown again. */
    override suspend fun connected(loginId: String) {
        if (enabled()) showing.reload(loginId)
    }

    /**
     * Forgets only now, since the removal can still fail before and leave the account with the user's
     * corrections. It does so on [main], where they are written, so that none made meanwhile is lost.
     */
    override suspend fun removed(loginId: String) {
        files.forget(loginId)
        if (!showing.handedOver && loginId !in kept.logins) return
        withContext(main) {
            kept.forget(loginId)
            events.forget(loginId)
        }
    }

    private fun enabled() = host.readBehavior().findDates
}

/**
 * Reads new mail for its dates while the app is [shown], after each list load, as far as Download
 * mail ahead allows, has the date model judge what is open, and asks again about calendar files still
 * waiting. It never returns.
 */
internal suspend fun DateServices.readAhead(shown: Flow<Boolean>) =
    foreground.whenQuiet(shown, QUIET_TIME) {
        withContext(CpuScheduler.shared.on(WorkPriority.Low)) {
            ahead.pass()
            judgeLeftOpen()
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

private suspend fun JmapConnections.savedLoginsOrNull(): List<JmapLogin>? =
    try {
        savedLogins()
    } catch (_: LoginStoreException) {
        null
    }

/** Runs [work] for one account, whose removal cancels the work without ending the caller's. */
internal suspend fun whileAccountStays(work: suspend () -> Unit) {
    try {
        work()
    } catch (expected: CancellationException) {
        currentCoroutineContext().ensureActive()
    }
}
