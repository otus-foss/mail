package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.dates.domain.ReadAhead
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

/** How much may be read ahead now. */
enum class AheadReach {
    Nothing,

    /** Only what arrived since the last pass. */
    NewMail,

    /** New mail and the first pass, which waits for a network that costs nothing. */
    Everything,
}

/**
 * Reads new mail for its dates before any list shows it, one record per mail as for a saved body,
 * without keeping the body. [keep] reads the bodies it is given and keeps their records beside
 * [cache]; [store] says where each login stands, so a pass cut short goes on from there. [reach]
 * is asked again before every request. A login whose server, store, or cache fails is left for the
 * next pass, and the others go on. See docs/dates.md.
 */
class DatesAhead(
    private val connections: JmapConnections,
    private val cache: MailCache,
    mailboxes: Mailboxes,
    sites: ServerSites,
    store: DeviceStore<String, ReadAhead>,
    private val reach: () -> AheadReach,
    keep: suspend (account: MailCache, loginId: String, emails: List<EmailObject>) -> Unit,
    trackForwards: Boolean = false,
    clock: Clock = Clock.System,
) {
    private val states = AheadStates(store, reach, clock)
    private val follower = AheadFollower(connections, mailboxes, states, reach, clock)
    private val reader =
        AheadReader(connections, mailboxes, states, reach, keep) { login ->
            sites.listed(login)?.let { AheadRules(it, clock.lookBackStart(), trackForwards) }
        }
    private val passing = Mutex()

    /** Queues each login's new mail, then reads the queues a few mails at a time, in turn. */
    suspend fun pass() =
        passing.withLock {
            reader.newPass()
            val logins =
                if (reach() == AheadReach.Nothing) {
                    emptyList()
                } else {
                    jmapCallOr(emptyList()) { connections.savedLogins() }
                }
            var waiting =
                logins.filter { login ->
                    forLogin(login.id) { account ->
                        follower.follow(login, account)
                        true
                    }
                }
            while (waiting.isNotEmpty()) {
                waiting = waiting.filter { login -> forLogin(login.id) { reader.step(login, it) } }
            }
        }

    /** Drops where a removed account stood. */
    suspend fun forget(loginId: String) = states.forget(loginId)

    /** Runs [work] for one account; false when it cannot go on now, as once the account is removed. */
    private suspend fun forLogin(
        loginId: String,
        work: suspend (MailCache) -> Boolean,
    ): Boolean =
        try {
            jmapCallOr(false) { cache.withAccount(loginId, work) }
        } catch (expected: CacheStorageException) {
            false
        } catch (expected: CancellationException) {
            currentCoroutineContext().ensureActive()
            false
        }
}
