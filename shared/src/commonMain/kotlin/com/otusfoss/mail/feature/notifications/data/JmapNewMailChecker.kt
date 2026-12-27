package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.core.jmap.ChangesMethod
import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.notifications.domain.AlertRules
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.feature.notifications.domain.NewMailChecker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Reads `Email/changes` since each login's saved state (RFC 8620, section 5.2) and reports created
 * mail that is unread, in an inbox, and not in a muted conversation. Alerted mail that changed
 * since is fetched again, and its alert cleared once it is read, out of the inbox, or deleted.
 * Logins are checked in parallel, each posts and saves as soon as it is read, and each fails
 * alone. When the saved logins cannot be read, nothing
 * happens and the next run tries again. Checks and [clearHandled] take turns, across instances,
 * so neither clears alerts while the other is posting them.
 */
class JmapNewMailChecker(
    private val connections: JmapConnections,
    private val mailboxes: Mailboxes,
    private val states: DeviceStore<String, String>,
    /** The user's phone rules for alerts; without them, only inbox mail alerts. */
    private val alertRules: AlertRules = AlertRules.InboxOnly,
    private val now: () -> Instant = { Clock.System.now() },
    /** Whether Find dates in mail is on, which gives the alerts of codes their end. */
    private val findDates: () -> Boolean = { false },
) : NewMailChecker {
    override suspend fun check(alerts: MailAlerts): Unit = updating.withLock { checkNow(alerts) }

    override suspend fun clearHandled(alerts: MailAlerts) {
        updating.withLock {
            val showing = alerts.showing().groupBy({ it.loginId }, { it.emailId })
            if (showing.isEmpty()) return
            val handled =
                coroutineScope {
                    jmapCallOr(emptyList()) { connections.savedLogins() }
                        .filter { it.id in showing }
                        .map { async { alone { handledOf(it, showing.getValue(it.id)) }.orEmpty() } }
                        .awaitAll()
                }.flatten()
            if (handled.isNotEmpty()) alerts.clear(handled)
        }
    }

    private suspend fun handledOf(
        login: JmapLogin,
        showing: List<String>,
    ): List<AlertedMail> =
        jmapCallOr(emptyList()) { mailboxes.handledAlerts(connections.mailAccount(login), showing, alertRules) }

    private suspend fun checkNow(alerts: MailAlerts) {
        val logins = jmapCallOr(null) { connections.savedLogins() } ?: return
        val saved = withContext(Dispatchers.IO) { states.read() }
        val showing = alerts.showing().groupBy({ it.loginId }, { it.emailId })
        val posting = Mutex()
        coroutineScope {
            logins.forEach { login ->
                launch {
                    val checked = alone { check(login, saved[login.id], showing[login.id].orEmpty()) }
                    if (checked != null) posting.withLock { post(alerts, checked) }
                }
            }
        }
    }

    private suspend fun post(
        alerts: MailAlerts,
        checked: LoginCheck,
    ) {
        // An account removed while its check ran gets no alert, and its state is not written back.
        val remaining = savedIds() ?: return
        val arrived =
            checked.mail
                .sortedBy { it.receivedAt }
                .takeIf { checked.loginId in remaining }
                .orEmpty()
        if (checked.loginId in remaining) {
            // Clearing first: Android may not list an alert it was just asked to show, so clearing
            // after could take an account for empty and remove its summary along with the new alert.
            if (checked.handled.isNotEmpty()) alerts.clear(checked.handled)
            if (arrived.isNotEmpty()) alerts.show(arrived)
        }
        withContext(Dispatchers.IO) {
            states.update { saved ->
                (checked.state?.let { saved + (checked.loginId to it) } ?: saved).filterKeys { it in remaining }
            }
        }
        // An account removed while its alerts posted takes them and its state along.
        if (savedIds()?.contains(checked.loginId) != false) return
        alerts.clear(arrived.map { AlertedMail(it.loginId, it.emailId) })
        alerts.forget(checked.loginId)
        withContext(Dispatchers.IO) { states.update { it - checked.loginId } }
    }

    private suspend fun savedIds(): Set<String>? =
        jmapCallOr(null) { connections.savedLogins() }?.map { it.id }?.toSet()

    private suspend fun check(
        login: JmapLogin,
        since: String?,
        showing: List<String>,
    ): LoginCheck =
        jmapCallOr(LoginCheck(login.id, state = null, mail = emptyList())) {
            val account = connections.mailAccount(login)
            since?.let { changesSince(account, it, showing) }
                ?: startFromNow(account, mailboxes.handledAlerts(account, showing, alertRules))
        }

    private suspend fun startFromNow(
        account: MailAccount,
        handled: List<AlertedMail> = emptyList(),
    ): LoginCheck {
        val state = account.connection.call(GetMethod(EmailType, account.id, JmapIds.Of(emptyList()))).state
        return LoginCheck(account.login.id, state, emptyList(), handled)
    }

    private suspend fun changesSince(
        account: MailAccount,
        since: String,
        showing: List<String>,
    ): LoginCheck {
        val changes =
            try {
                changePages(account, since)
            } catch (error: JmapException.MethodError) {
                // The server forgot the old state; start again from now rather than report old
                // mail, and look at every alert, since any of them may have changed.
                if (error.type != CANNOT_CALCULATE_CHANGES) throw error
                null
            } ?: return startFromNow(account, mailboxes.handledAlerts(account, showing, alertRules))
        // Mail listed as created has an alert when a check posted it and could not save its state.
        val changed = showing.filter { it in changes.touched || it in changes.created }
        return LoginCheck(
            account.login.id,
            changes.state,
            mailboxes.unreadInInbox(account, changes.created.takeLast(MAX_FETCHED), alertRules, findDates(), now()),
            mailboxes.handledAlerts(account, changed, alertRules),
        )
    }

    /**
     * Every page of changes since [since], or null past [MAX_PAGES]: saving a state short of the
     * newest would alert older mail now and the newest only later, so that far behind starts again,
     * as does a login whose pages take longer than [PAGES_WAIT].
     */
    private suspend fun changePages(
        account: MailAccount,
        since: String,
    ): Changes? {
        var changes = Changes(since)
        val deadline = now() + PAGES_WAIT
        repeat(MAX_PAGES) {
            val page = account.connection.call(ChangesMethod(EmailType, account.id, changes.state, MAX_CHANGES))
            changes =
                Changes(
                    page.newState,
                    changes.created + page.created,
                    changes.touched + page.updated + page.destroyed,
                )
            if (!page.hasMoreChanges || now() > deadline) return changes.takeUnless { page.hasMoreChanges }
        }
        return null
    }

    private class Changes(
        val state: String,
        val created: List<String> = emptyList(),
        val touched: Set<String> = emptySet(),
    )

    private class LoginCheck(
        val loginId: String,
        /** Null when the check failed and the saved state stays. */
        val state: String?,
        val mail: List<NewMail>,
        val handled: List<AlertedMail> = emptyList(),
    )

    private companion object {
        const val CANNOT_CALCULATE_CHANGES = "cannotCalculateChanges"
        const val MAX_CHANGES = 100

        /** Pages carry only ids, so a check reads them all up to this many, to reach the newest mail. */
        const val MAX_PAGES = 100

        /** After a long time offline, only the latest messages are worth a notification. */
        const val MAX_FETCHED = 50

        /** Android stops a worker after about ten minutes, so no one server's pages get to use them up. */
        val PAGES_WAIT = 1.minutes

        /** One per process, since each run builds its own checker. */
        val updating = Mutex()
    }
}

/** [work] for one login, or null when its account changes under it. */
private suspend fun <T> alone(work: suspend () -> T): T? =
    try {
        work()
    } catch (expected: CancellationException) {
        // Removing an account cancels its readers, which must not end the other logins' checks.
        currentCoroutineContext().ensureActive()
        null
    }
