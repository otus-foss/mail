package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.cache.AccountMailCache
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.QueueFailure
import com.otusfoss.mail.core.mail.QueueTries
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.queueFailure
import com.otusfoss.mail.core.messages.domain.isDeviceDraftId
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Marks and moves as `Email/set` patches (RFC 8621, section 4.6) that wait for the server, kept in
 * [store] by login and email, so a change made offline or just before the app closed still
 * arrives. A change shows in [cache] at once. A later patch of an email merges into the one
 * waiting. The patches only set or remove keys, so sending one twice changes nothing more. The
 * changes that arrive while the login is busy are saved at once and go out together next. [wake]
 * asks the platform to try again once the network is back. [store] is read and written on [io].
 * Without a store, changes last as long as the process. [sent] hears the changes the server took,
 * by Email id, and [refused] those it will never take.
 */
class EmailChangeQueue(
    private val connections: JmapConnections,
    private val cache: MailCache,
    store: DeviceStore<String, Map<String, JsonObject>>?,
    private val wake: (Instant) -> Unit = {},
    private val now: () -> Instant = { Clock.System.now() },
    io: CoroutineContext = Dispatchers.IO,
    private val sent: suspend (loginId: String, patches: Map<String, JsonObject>) -> Unit = { _, _ -> },
    private val refused: suspend (loginId: String, patches: Map<String, JsonObject>) -> Unit = { _, _ -> },
) : LoginLifecycle {
    // A login's changes go out one batch after another, in the order they were made.
    private val locks = LoginLocks()

    // Tracks syncs over an empty cache. Listed before this queue, it lets a removal end them instead of waiting.
    internal val syncs = AccountMailCache(InMemoryMailCache())

    private val changes = WaitingChanges(store, io)
    private val tries = mutableMapOf<String, QueueTries>()

    /**
     * Queues [patches] of [loginId]'s emails and sends every change the login has waiting. Returns
     * the emails whose change the server made or that wait for it, which show in the cache at
     * once; the server refused the others. A draft waiting on the device has no Email on the
     * server, and its id is not a valid JMAP id, so its change is never queued and counts as refused.
     *
     * [patches] are saved before this waits for the login, so a caller that stops waiting, or an
     * app that closes, leaves them to the next send. Whoever gets the login first sends for all that
     * wait. Two changes of one email still go one after the other, so each caller hears its own answer.
     */
    internal suspend fun update(
        loginId: String,
        patches: Map<String, JsonObject>,
    ): Set<String> {
        val sendable = patches.filterKeys { !isDeviceDraftId(it) }
        if (sendable.isEmpty()) return emptySet()
        val round = changes.add(loginId, sendable)
        return locks.of(loginId).withLock {
            while (round.refused == null) send(loginId)
            sendable.keys - round.refused.orEmpty()
        }
    }

    /**
     * Sends [loginId]'s waiting changes, then runs [sync], which rewrites the login's cached mail
     * from the server, and shows what still waits on top of it. Changes made meanwhile wait for the
     * sync to end, so it never writes back a copy the server had before it confirmed one of them.
     */
    internal suspend fun <T> syncing(
        loginId: String,
        sync: suspend () -> T,
    ): T =
        locks.of(loginId).withLock {
            sendAll(loginId)
            val result = syncs.inAccount(loginId) { sync() }
            cache.show(loginId, changes.of(loginId))
            result
        }

    /**
     * Sends [loginId]'s waiting changes, then runs [remove] only once none wait, so deleting for
     * good reads the folders as the user left them. Null when some still wait, such as offline or
     * after a server error. Changes made during that send wait for [remove] to end.
     */
    internal suspend fun <T> afterSending(
        loginId: String,
        remove: suspend () -> T,
    ): T? =
        locks.of(loginId).withLock {
            if (sendAll(loginId).left.isEmpty()) remove() else null
        }

    /** Sends every login's waiting changes. True when some still wait for the network or server. */
    suspend fun flushAll(): Boolean =
        changes.logins().fold(false) { retry, loginId ->
            locks.of(loginId).withLock { sendAll(loginId).retry } || retry
        }

    /**
     * Lets a send under way finish, and sends what was just made, while the login can still sign in.
     * A removal that stops loses nothing.
     */
    override suspend fun removing(loginId: String) {
        locks.of(loginId).withLock {
            if (changes.unanswered(loginId) > 0) sendAll(loginId)
        }
    }

    /** Drops [loginId]'s changes, which must not wait for the account to be added again. */
    override suspend fun removed(loginId: String) {
        locks.of(loginId).withLock {
            tries.remove(loginId)
            changes.drop(loginId)
        }
    }

    /** Sends every change [loginId] has waiting now, round by round, and returns how the last send ended. */
    private suspend fun sendAll(loginId: String): SendResult {
        repeat(changes.unanswered(loginId) - 1) { send(loginId) }
        return send(loginId)
    }

    /**
     * Sends [loginId]'s oldest round with what waited before it, and drops each change the server
     * answered. Refused emails and emails that fail unclearly too many times leave the queue and the
     * cache. A caller that stops waiting ends the request, but not the bookkeeping after its answer,
     * which others wait for too.
     */
    private suspend fun send(loginId: String): SendResult {
        val taken = changes.take(loginId)
        tries[loginId]?.reset(taken.fresh.keys)
        val result = if (taken.waiting.isEmpty()) SendResult() else deliver(loginId, taken.waiting)
        withContext(NonCancellable) { settle(loginId, taken, result) }
        return result
    }

    private suspend fun deliver(
        loginId: String,
        waiting: Map<String, JsonObject>,
    ): SendResult =
        when (val target = connections.accountFor(loginId)) {
            is QueueAccount.Ready -> {
                val run = sendBatches(target.account, waiting, tries.getOrPut(loginId) { QueueTries() })
                SendResult(run.left, run.refused, retry = run.left.isNotEmpty() && run.retry, limited = run.limited)
            }

            QueueAccount.Drop -> {
                SendResult(refused = waiting.keys)
            }

            is QueueAccount.Wait -> {
                SendResult(left = waiting, retry = target.retry)
            }
        }

    private suspend fun settle(
        loginId: String,
        taken: TakenChanges,
        result: SendResult,
    ) {
        if (result.left.isEmpty()) tries.remove(loginId) else tries[loginId]?.keep(result.left.keys)
        changes.settle(loginId, taken, result.left, result.refused)
        if (result.retry) wake(if (result.limited) now() + RATE_LIMIT_WAIT else now())
        if (result.refused.isNotEmpty()) {
            cache.forgetEmails(loginId, result.refused)
            refused(loginId, taken.waiting.filterKeys { it in result.refused })
        }
        val accepted = taken.waiting - result.left.keys - result.refused
        if (accepted.isNotEmpty()) sent(loginId, accepted)
        val shown = taken.fresh - result.refused
        if (shown.isNotEmpty()) cache.show(loginId, shown)
    }
}

private sealed interface QueueAccount {
    class Ready(
        val account: MailAccount,
    ) : QueueAccount

    data object Drop : QueueAccount

    class Wait(
        val retry: Boolean,
    ) : QueueAccount
}

private suspend fun JmapConnections.accountFor(loginId: String): QueueAccount =
    try {
        mailAccount(loginId)?.let(QueueAccount::Ready) ?: QueueAccount.Drop
    } catch (_: JmapException.Unsupported) {
        // A login without mail never takes the changes.
        QueueAccount.Drop
    } catch (error: JmapException) {
        QueueAccount.Wait(error.queueFailure().retries)
    } catch (_: LoginStoreException) {
        QueueAccount.Wait(retry = false)
    }

/** What a send [left] waiting and what the server [refused]; it took the rest. */
private class SendResult(
    val left: Map<String, JsonObject> = emptyMap(),
    val refused: Set<String> = emptySet(),
    val retry: Boolean = false,
    val limited: Boolean = false,
)

private val QueueFailure.retries: Boolean
    get() = this == QueueFailure.RetryLater || this == QueueFailure.Unclear

/**
 * These patches with [later] ones merged in, email by email. A later key wins; setting a whole
 * property replaces the keys below it, and a key below a property sent whole changes that value,
 * because one patch cannot name a path and a path inside it (RFC 8620, section 5.3).
 */
internal fun Map<String, JsonObject>.merged(later: Map<String, JsonObject>): Map<String, JsonObject> =
    this + later.mapValues { (id, patch) -> get(id)?.mergedPatch(patch) ?: patch }

private fun JsonObject.mergedPatch(later: JsonObject): JsonObject =
    JsonObject(
        later.entries.fold(toMap()) { patch, (path, value) ->
            val property = path.substringBefore('/')
            when {
                path == property -> patch.filterKeys { !it.startsWith("$property/") } + (path to value)
                patch[property] is JsonObject -> JsonObject(patch).patchedAt(path, value)
                else -> patch + (path to value)
            }
        },
    )

/** Shows [patches] in the cached emails; a cache failure does not undo a queued change. */
private suspend fun MailCache.show(
    loginId: String,
    patches: Map<String, JsonObject>,
) {
    withAccount(loginId) { accountCache ->
        try {
            accountCache.patchEmails(loginId, patches)
        } catch (expected: CacheStorageException) {
            // The server has the change or will; the next sync shows it.
        }
    }
}

private suspend fun MailCache.forgetEmails(
    loginId: String,
    ids: Set<String>,
) {
    withAccount(loginId) { accountCache ->
        try {
            accountCache.write(loginId) {
                remove(CacheKind.Email, ids)
                remove(CacheKind.Member, ids)
            }
        } catch (expected: CacheStorageException) {
            // A stale row stays until the next full load.
        }
    }
}

private val RATE_LIMIT_WAIT = 1.minutes
