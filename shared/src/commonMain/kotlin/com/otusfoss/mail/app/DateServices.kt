package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.dates.data.DateRecords
import com.otusfoss.mail.core.dates.data.MailDateReader
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.ServerSites
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * Keeps [kept], the dates in mail, in step with the bodies on the device. While Find dates in mail
 * is off it reads and saves nothing. [kept] changes on [main] only. One for the process; see
 * docs/dates.md.
 */
class DateServices internal constructor(
    private val connections: JmapConnections,
    private val cache: MailCache,
    private val sites: ServerSites,
    stores: MailDeviceStores,
    private val host: MailPlatform,
    private val main: CoroutineContext,
) : LoginLifecycle {
    /** The dates in mail, for every screen. */
    val kept = MailDates(stores.dates, ::enabled)

    private val records = DateRecords(cache, MailDateReader(trackForwards = host.trackForwards), ::serverSite)
    private val loading = Mutex()
    private var loaded = false

    /** Whether anything went to [kept], which a removal then has to take back on [main]. */
    @Volatile
    private var handedOver = false

    /** Shows the records saved before. It does so once per process, and a caller waits until it is done. */
    suspend fun load() {
        if (!enabled()) return
        loading.withLock {
            if (loaded) return
            // Logins that cannot be read now, as before the first unlock, are tried again by the next call.
            val logins = savedLogins() ?: return
            logins.forEach { showSaved(it.id) }
            loaded = true
        }
    }

    /** Reads [emails], whose bodies were just saved in [account]. */
    internal suspend fun bodiesSaved(
        account: MailCache,
        loginId: String,
        emails: List<EmailObject>,
    ) {
        if (!enabled()) return
        // The saved records go in first, so they never replace what is read now.
        load()
        whileAccountStays {
            val read = records.read(account, loginId, emails)
            if (read.isNotEmpty()) cache.withAccount(loginId) { hand(loginId, read) }
        }
    }

    /** Reads every body on the device that this version of the finder has not read. */
    suspend fun readMissing() {
        if (!enabled()) return
        load()
        savedLogins().orEmpty().forEach { login ->
            whileAccountStays { records.readMissing(login.id) { hand(login.id, it) } }
        }
    }

    /** New credentials end a load of this login under way, so its records are shown again. */
    override suspend fun connected(loginId: String) {
        if (!enabled()) return
        loading.withLock { if (loaded) showSaved(loginId) }
    }

    override suspend fun removed(loginId: String) {
        if (handedOver || kept.holds(loginId)) withContext(main) { kept.forget(loginId) }
    }

    private fun enabled() = host.readBehavior().findDates

    private suspend fun showSaved(loginId: String) =
        whileAccountStays { cache.withAccount(loginId) { hand(loginId, records.saved(loginId)) } }

    /** Call it while the account is held, so that a removal cancels it. */
    private suspend fun hand(
        loginId: String,
        records: Map<String, DateRecord>,
    ) {
        if (records.isEmpty()) return
        handedOver = true
        withContext(main) { kept.add(loginId, records) }
    }

    /** Runs [work] for one account, whose removal cancels the work without ending the caller's. */
    private suspend fun whileAccountStays(work: suspend () -> Unit) {
        try {
            work()
        } catch (expected: CancellationException) {
            currentCoroutineContext().ensureActive()
        }
    }

    private suspend fun savedLogins(): List<JmapLogin>? =
        try {
            connections.savedLogins()
        } catch (_: LoginStoreException) {
            null
        }

    /** The domain of the login's server, or empty while it is unknown. */
    private suspend fun serverSite(loginId: String): String =
        sites.known(loginId).ifEmpty {
            savedLogins()?.firstOrNull { it.id == loginId }?.let { sites.find(it) }.orEmpty()
        }
}
