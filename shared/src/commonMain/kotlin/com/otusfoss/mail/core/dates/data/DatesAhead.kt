package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.TimeSource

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
 * [cache], which also says where each login stands, so a pass cut short goes on from there.
 * [reach] is asked again before each login, each page of a listing and each batch. [judge] is the
 * version of the judge [keep] has now, if any: a new one has the earlier mail read again. A login whose
 * server or cache fails is left for the next pass. See docs/dates.md.
 */
class DatesAhead(
    private val connections: JmapConnections,
    private val cache: MailCache,
    mailboxes: Mailboxes,
    sites: ServerSites,
    private val reach: () -> AheadReach,
    keep: suspend (account: MailCache, loginId: String, emails: List<EmailObject>) -> Unit,
    trackForwards: Boolean = false,
    judge: () -> Int? = { null },
    private val clock: Clock = Clock.System,
    time: TimeSource = TimeSource.Monotonic,
) {
    private val follower = AheadFollower(connections, mailboxes, reach, clock, judge)
    private val reader =
        AheadReader(connections, mailboxes, reach, keep, time, judge) { login ->
            sites.listed(login)?.let { AheadRules(it, clock.lookBackStart(), trackForwards) }
        }
    private val passing = Mutex()

    /** When each login last went first in a pass. */
    private val leads = Turns<String>()

    /**
     * Queues and reads each login's new mail, one login after the other. The login that has gone
     * longest without leading a pass goes first, so each one leads one pass in as many as there are
     * logins, however slow the other servers are.
     */
    suspend fun pass() =
        passing.withLock {
            reader.newPass()
            val logins = savedLogins().sortedBy { leads.rank(it.id) }
            leads.take(logins.take(1).map { it.id })
            logins.forEach { login -> if (reach() != AheadReach.Nothing) turn(login) }
        }

    private suspend fun savedLogins(): List<JmapLogin> =
        orLater(emptyList()) { if (reach() == AheadReach.Nothing) emptyList() else connections.savedLogins() }

    /** One login's share of a pass. */
    private suspend fun turn(login: JmapLogin) =
        orLater(Unit) {
            cache.withAccount(login.id) { account ->
                val place = AheadPlace(account, login.id, reach, clock)
                follower.follow(login, place)
                do {
                    val more = reader.step(login, place)
                } while (more)
            }
        }

    /**
     * [work], or [otherwise] when it cannot be done now, whatever failed: the server, the cache,
     * or the account, which was removed meanwhile. A later pass tries again, so only the caller's
     * own cancellation gets out.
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
