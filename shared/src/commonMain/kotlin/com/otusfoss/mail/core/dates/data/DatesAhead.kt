package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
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
 * is asked again before each login, each page of a listing and each batch. A login whose server,
 * store, or cache fails is left for the next pass, which takes it after the others. See
 * docs/dates.md.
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

    /** The logins whose last turn failed or was cut short. */
    private val unfinished = mutableSetOf<String>()

    /**
     * Queues and reads each login's new mail, one login after the other, so a slow server holds up
     * only its own mail. A login whose last turn did not end goes after the others.
     */
    suspend fun pass() =
        passing.withLock {
            reader.newPass()
            savedLogins().sortedBy { it.id in unfinished }.forEach { login ->
                if (reach() != AheadReach.Nothing) {
                    unfinished += login.id
                    if (turn(login)) unfinished -= login.id
                }
            }
        }

    /** Drops where a removed account stood. */
    suspend fun forget(loginId: String) = states.forget(loginId)

    private suspend fun savedLogins(): List<JmapLogin> =
        orLater(emptyList()) { if (reach() == AheadReach.Nothing) emptyList() else connections.savedLogins() }

    /** One login's share of a pass; false when it failed. */
    private suspend fun turn(login: JmapLogin): Boolean =
        orLater(false) {
            cache.withAccount(login.id) { account ->
                follower.follow(login, account)
                do {
                    val more = reader.step(login, account)
                } while (more)
                true
            }
        }

    /**
     * [work], or [otherwise] when it cannot be done now, whatever failed: the server, the cache, a
     * device store on a full disk, or the account, which was removed meanwhile. A later pass tries
     * again, so only the caller's own cancellation gets out.
     */
    private suspend fun <T> orLater(
        otherwise: T,
        work: suspend () -> T,
    ): T =
        try {
            work()
        } catch (expected: CancellationException) {
            currentCoroutineContext().ensureActive()
            otherwise
        } catch (expected: Exception) {
            otherwise
        }
}
