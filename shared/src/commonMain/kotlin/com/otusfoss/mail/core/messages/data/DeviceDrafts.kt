package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftException
import com.otusfoss.mail.core.messages.domain.DraftFailure
import com.otusfoss.mail.core.messages.domain.DraftFollower
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.HandedDrafts
import com.otusfoss.mail.core.messages.domain.WaitingDraft
import com.otusfoss.mail.core.messages.domain.WaitingDraftList
import com.otusfoss.mail.core.messages.domain.isDeviceDraftId
import com.otusfoss.mail.core.messages.domain.newDeviceDraftId
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Saves drafts through [server], and keeps a draft the server cannot be reached for in [store], so
 * what was written offline survives the app closing. Such a save counts as made: it returns a
 * device id (see `isDeviceDraftId`) that later saves, discards, and sends take like an Email id.
 * A discard the server cannot be reached for waits the same way. [flush] sends what waits once the
 * server answers, and [wake] asks the platform to run it when the network is back. [store] is read
 * and written on [io]. Without a store, waiting drafts last as long as the process.
 *
 * Each login's saves, discards, and flushes take turns, so a flush and the page that edits the same
 * draft never store it twice. Lists never wait for them. [follower] hears of each id a draft gets.
 */
class DeviceDrafts(
    private val server: DraftRepository,
    store: DeviceStore<String, WaitingDraft>?,
    wake: (Instant) -> Unit = {},
    now: () -> Instant = { Clock.System.now() },
    private val newId: () -> String = ::newDeviceDraftId,
    io: CoroutineContext = Dispatchers.IO,
    private val follower: DraftFollower = DraftFollower { _, _ -> },
) : DraftRepository by server,
    LoginLifecycle {
    private val shelf = WaitingDraftShelf(store, io, now, wake)
    private val turns = LoginLocks()

    /** The drafts that wait, for the lists that show them and the pages that open them. */
    val list =
        DeviceDraftList(shelf) { loginId, id -> turns.of(loginId).withLock { discard(loginId, id, shelf.all()[id]) } }

    /** Hands waiting drafts to the outbox as they are sent, and takes them back on Undo. */
    val outbox: HandedDrafts = OutboxDrafts(shelf, turns, ::keep)

    override suspend fun withCurrentId(
        accountId: String,
        emailId: String,
        use: suspend (emailId: String) -> Unit,
    ) = turns.of(accountId).withLock {
        val arrived = if (emailId in shelf.all()) null else shelf.serverCopy(emailId, waiting = null)
        use(arrived ?: emailId)
    }

    override suspend fun save(draft: Draft): Result<String> =
        turns.of(draft.accountId).withLock {
            val waiting = draft.emailId?.let { shelf.all()[it] }?.takeUnless { it.discarded }
            val copy = draft.copy(emailId = shelf.serverCopy(draft.emailId, waiting))
            val result =
                replacedCopy(
                    draft.accountId,
                    copy.emailId,
                    waiting,
                    draft.emailId,
                ).then { server.save(copy.copy(emailId = it)) }
            if (waiting == null && result.isSuccess) shelf.supersede(draft.emailId)
            when {
                result.isUnreachable -> {
                    wait(draft, copy, waiting, otherwise = result)
                }

                result.isSuccess -> {
                    follower.follow(draft.accountId, setOfNotNull(draft.emailId, copy.emailId), result.getOrThrow())
                    if (waiting != null) shelf.arrive(waiting.id, result.getOrThrow())
                    result
                }

                // What was typed since still replaces the waiting copy, so a refusal loses none of it.
                else -> {
                    if (waiting != null) shelf.keep(waiting.id, copy.withoutUnuploaded())
                    result
                }
            }
        }

    override suspend fun keep(draft: Draft): String =
        turns.of(draft.accountId).withLock {
            val waiting = draft.emailId?.let { shelf.all()[it] }?.takeUnless { it.discarded }
            wait(draft, draft.copy(emailId = shelf.serverCopy(draft.emailId, waiting)), waiting).getOrThrow()
        }

    override suspend fun discard(
        accountId: String,
        emailId: String,
    ): Result<Unit> = turns.of(accountId).withLock { discard(accountId, emailId, shelf.all()[emailId]) }

    /**
     * Sends what waits for [loginId], or for every login, to the server, the oldest first. A draft
     * the server refuses stays on the device for the next try. True when the server could not be
     * reached, so what is left waits for the network.
     */
    suspend fun flush(loginId: String? = null): Boolean =
        shelf
            .all()
            .values
            .filter { loginId == null || it.loginId == loginId }
            .sortedBy { it.savedMillis }
            .groupBy { it.loginId }
            .map { (login, due) -> turns.of(login).withLock { send(due) } }
            .any { it }

    /** Lets a save under way finish while the login can still sign in. A removal that stops loses nothing. */
    override suspend fun removing(loginId: String): Unit = turns.of(loginId).withLock {}

    /** Drops [loginId]'s waiting drafts, which must not wait for the account to be added again. */
    override suspend fun removed(loginId: String) {
        turns.of(loginId).withLock { shelf.change { all -> all.filterValues { it.loginId != loginId } } }
    }

    /**
     * Keeps [copy], which names the server's copy [draft] replaces, under [waiting]'s id or a new
     * one, and returns that id. For a save, which counts as made only once the device stored the
     * draft, [otherwise] is returned when it could not, and nothing is kept.
     */
    private suspend fun wait(
        draft: Draft,
        copy: Draft,
        waiting: WaitingDraft?,
        otherwise: Result<String>? = null,
    ): Result<String> {
        val id = waiting?.id ?: newId()
        val stored = shelf.keep(id, copy.withoutUnuploaded(), onlyStored = otherwise != null)
        if (!stored && otherwise != null) return otherwise
        if (waiting == null) shelf.supersede(draft.emailId)
        follower.follow(draft.accountId, setOfNotNull(draft.emailId, copy.emailId), id)
        return Result.success(id)
    }

    /** Sends [due] in order; true when the server could not be reached. */
    private suspend fun send(due: List<WaitingDraft>): Boolean {
        for (listed in due) {
            // A page may have saved or discarded it while this flush waited for its turn.
            val waiting = shelf.all()[listed.id] ?: continue
            val result =
                copyStillDraft(waiting.loginId, waiting.draft.emailId).then { replaced ->
                    when {
                        !waiting.discarded -> server.save(waiting.draft.copy(emailId = replaced))
                        replaced != null -> server.discard(waiting.loginId, replaced).map { null }
                        else -> Result.success(null)
                    }
                }
            when {
                result.isUnreachable -> {
                    return true
                }

                result.isSuccess || waiting.discarded -> {
                    // A refused discard leaves the server's copy, which keeps what the draft had.
                    val left = if (result.isSuccess) result.getOrNull() else waiting.draft.emailId
                    follower.follow(waiting.loginId, setOfNotNull(waiting.id, waiting.draft.emailId), left)
                    shelf.arrive(waiting.id, result.getOrNull())
                }
            }
        }
        return false
    }

    /**
     * Drops the waiting draft [id] and destroys the server's copy it names. The draft becomes a
     * discarded entry before the server is asked, so the lists hide that copy and a process that
     * ends meanwhile still destroys it; the entry goes once the server has answered. The copy may be
     * one a page left behind long ago, so it is looked up first in case another client sent it.
     */
    private suspend fun discard(
        loginId: String,
        id: String,
        waiting: WaitingDraft?,
    ): Result<Unit> {
        val replaced = shelf.serverCopy(id, waiting)
        if (waiting == null) shelf.supersede(id)
        val entry = waiting?.id ?: newId()
        if (replaced != null) shelf.keep(entry, Draft(loginId, emailId = replaced), discarded = true)
        // The server's copy keeps what the draft had until the server has destroyed it.
        follower.follow(loginId, setOfNotNull(id, replaced), to = replaced)
        val result =
            copyStillDraft(loginId, replaced).then { copy ->
                copy?.let { server.discard(loginId, it) } ?: Result.success(Unit)
            }
        if (result.isSuccess) follower.follow(loginId, setOfNotNull(replaced), to = null)
        if (!result.isUnreachable) shelf.change { it - entry }
        return if (result.isUnreachable) Result.success(Unit) else result
    }
}

/**
 * [copy] when the server still holds it as a draft; null when it is gone or another client sent it,
 * which keeps its id (RFC 8621, section 7.5), so it must not be destroyed.
 */
private suspend fun DeviceDrafts.copyStillDraft(
    loginId: String,
    copy: String?,
): Result<String?> =
    if (copy == null) Result.success(null) else isDraft(loginId, copy).map { draft -> copy.takeIf { draft } }

/**
 * The copy a save destroys: [replaced], unless [copyStillDraft] says otherwise. Only a copy a
 * [waiting] draft named before time offline is looked up; a page's own recent copy is not.
 */
private suspend fun DeviceDrafts.replacedCopy(
    loginId: String,
    replaced: String?,
    waiting: WaitingDraft?,
    emailId: String?,
): Result<String?> =
    // A device id still names the copy its draft replaced after Undo of a send, so it is looked up too.
    if (replaced == null || (waiting == null && emailId?.let(::isDeviceDraftId) != true)) {
        Result.success(replaced)
    } else {
        copyStillDraft(loginId, replaced)
    }

/** Tells this follower that the draft [loginId] had under each of [ids] is now [to], or gone for null. */
private suspend fun DraftFollower.follow(
    loginId: String,
    ids: Set<String>,
    to: String?,
) = (ids - setOfNotNull(to)).forEach { id -> moved(MessageKey(loginId, id), to?.let { MessageKey(loginId, it) }) }

private inline fun <T, R> Result<T>.then(next: (T) -> Result<R>): Result<R> = fold(next) { Result.failure(it) }

/** What [DeviceDrafts] keeps on the device, as the lists that show it and the pages that open it read it. */
class DeviceDraftList internal constructor(
    private val shelf: WaitingDraftShelf,
    private val discard: suspend (loginId: String, id: String) -> Result<Unit>,
) : WaitingDraftList {
    override suspend fun waiting(loginId: String): List<WaitingDraft> =
        shelf
            .all()
            .values
            .filter { it.loginId == loginId }
            .sortedByDescending { it.savedMillis }

    override suspend fun drop(id: String): Boolean {
        val waiting = shelf.all()[id]?.takeUnless { it.discarded } ?: return false
        discard(waiting.loginId, id)
        return true
    }

    /** The draft that waits under [id], which keeps that id; null when none does. */
    suspend fun load(id: String): Draft? =
        shelf.all()[id]?.takeUnless { it.discarded }?.let { it.draft.copy(emailId = it.id) }

    /** The Email the draft that waited under [id] became in this process; null when it did not. */
    suspend fun arrivedAs(id: String): String? = shelf.serverCopy(id, waiting = null)
}

/** Whether a save failed only because the server could not be reached, so trying again later can work. */
private val Result<*>.isUnreachable: Boolean
    get() = ((exceptionOrNull() as? DraftException)?.failure as? DraftFailure.Mail)?.failure == MailFailure.Unreachable

/** Files attached offline have no upload, so they are not kept in a waiting draft. */
private fun Draft.withoutUnuploaded(): Draft = copy(attachments = attachments.filter { it.uploadedTo(accountId) })
