package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.messages.domain.AnsweredMessage
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.HandedDrafts
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.messages.domain.SendCancel
import com.otusfoss.mail.core.messages.domain.SendException
import com.otusfoss.mail.core.messages.domain.SendFailure
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.core.messages.domain.accountId
import com.otusfoss.mail.core.messages.domain.answered
import com.otusfoss.mail.core.messages.domain.isDeviceDraftId
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Messages handed over for sending, kept in [store] until their send is final on the server, so a
 * closed app or a dropped connection loses none. Each gets its own Message-ID, so after a send whose
 * answer was lost, the [server] can tell whether it went before it goes again. A message the
 * server holds for Undo stays as well, so Undo and sending it early, both through the [server], still
 * happen when the app closes before the server answers. [wake] asks the platform to run [resume]
 * at a time even if the app is closed by then. [store] is read and written on [io]. Without a
 * store, messages last as long as the process.
 * A draft that waited on the device leaves [drafts] only once its entry is saved, and an Undo
 * that stops it before any try gives it back, so it is never in neither. A message that should come
 * back without a reply gets its reminder from [reminders] once the server has it. A message handed
 * over after its account was [removed] is dropped like the ones that waited then.
 */
class MailOutbox(
    store: DeviceStore<String, String>?,
    server: OutboxServer,
    private val wake: (Instant) -> Unit = {},
    private val now: () -> Instant = { Clock.System.now() },
    io: CoroutineContext = Dispatchers.IO,
    internal val drafts: HandedDrafts = HandedDrafts.None,
    reminders: Reminders? = null,
    private val removed: suspend (accountId: String) -> Boolean = { false },
) {
    // One send at a time, so Undo, a retry, and a background run never send the same message twice.
    internal val lock = Mutex()
    private val entries = OutboxEntries(store, io)
    private val reminding = OutboxReminders(entries, reminders)
    private val dropped = MutableStateFlow<Set<String>>(emptySet())
    private val sends =
        OutboxSends(entries, reminding, server.sender, server.checker, wake, now) { id -> dropped.update { it + id } }
    private val holds = OutboxHolds(entries, reminding, server.scheduled, server.checker, wake, now)

    /** Keeps each Undo the moment it is tapped, before the server hears of it. */
    val undos = OutboxUndos(entries, wake, now)

    /** The reminders of the messages it sent. */
    val reminders = SentReminders(lock, entries, reminding)

    /**
     * The ids of the messages this process dropped before they went, with their account or because
     * another client canceled them.
     */
    val droppedUnsent: StateFlow<Set<String>> = dropped

    /**
     * Keeps [draft] under [id] to go at [due], or at [sendAt] when the user chose a time, and
     * returns the id. With a [replyWait] it comes back when nobody replies by then. While a save
     * of the draft still runs, [saved] gives the draft once that ended, naming the copy it stored.
     * The message is kept before that, so closing the app meanwhile loses none.
     */
    suspend fun add(
        draft: Draft,
        answered: AnsweredMessage?,
        due: Instant,
        sendAt: Instant? = null,
        id: String = newOutboxId(),
        replyWait: ReplyWait? = null,
        saved: suspend () -> Draft = { draft },
    ): String {
        val entry =
            OutboxEntry(
                id,
                draft.copy(emailId = draft.emailId?.takeUnless(::isDeviceDraftId), messageId = "$id@otus.mail"),
                answered,
                due.toEpochMilliseconds(),
                sendAt?.toEpochMilliseconds(),
                deviceDraftId = draft.emailId?.takeIf(::isDeviceDraftId),
                replyWait = replyWait,
            )
        lock.withLock {
            // A removal that ended meanwhile has dropped its messages already, and would not drop this one.
            val gone = removed(draft.accountId)
            if (gone) dropped.update { it + id } else entries.add(entry.copy(withdrawn = id in undos))
        }
        // Later than the app itself sends it, so a background run only takes over from a closed app.
        wake(due + BACKGROUND_DELAY)
        val latest = saved()
        val sending = drafts.forSending(latest)
        lock.withLock { entries.replaceCopy(id, sending.emailId, latest.emailId?.takeIf(::isDeviceDraftId)) }
        drafts.handedOver(latest)
        return id
    }

    /**
     * Takes a message back, as on Undo, and says what became of it. The server is asked at once to
     * cancel a hold it has, or may have when an earlier try got no answer. While it cannot be
     * reached, the message stays as withdrawn and [resume] asks again. A missing message already
     * went, unless a [resume] in this process took it back.
     */
    suspend fun cancel(id: String): SendCancel =
        lock.withLock {
            val entry =
                entries.find(id)?.takeUnless { it.onlyReminds }
                    ?: return@withLock holds.takenBack(id) ?: SendCancel.Final
            val outcome = holds.withdraw(entry)
            // A message no try handed over is still the device's draft; one the server held is its draft again.
            if (!entry.attempted) entry.deviceDraftId?.let { drafts.takenBack(entry.draft.copy(emailId = it)) }
            outcome
        }

    /**
     * Forgets a message the user took back to edit, as from a "Couldn't send" toast, or a discard
     * the user undid. False when it was gone already.
     */
    suspend fun drop(id: String): Boolean =
        lock.withLock {
            val kept = entries.find(id) != null
            entries.remove(id)
            kept
        }

    /**
     * Sends message [id] now, or for the server to hold until [holdUntil]. A message an earlier try
     * may have sent is looked for first. The result holds the server's copy, or null when it went
     * before. A missing message counts as sent, unless it was dropped before it went, and so does
     * one the server holds or the user took back, which this call leaves alone. A message stays
     * after a failure: on a dropped connection to go again by itself, otherwise with a
     * [OutboxProblem] until the user acts. The caller shows that failure, so [offers] leaves the
     * message out for the rest of this process.
     */
    suspend fun send(
        id: String,
        holdUntil: Instant? = null,
    ): Result<SentMessage?> =
        lock.withLock {
            val entry = entries.find(id)?.takeUnless { it.withdrawn || it.held != null || it.onlyReminds }
            if (entry == null) dropped.value.missing(id, null) else entries.shown(id, sends.deliver(entry, holdUntil))
        }

    /**
     * Sends message [id], which the server holds for Undo, at once. The request is kept first, so
     * [resume] tries again until the server answers. A missing message is taken as in [send]. A
     * refused one stays with a [OutboxProblem] and its copy, a draft again, to open; the caller
     * shows that too.
     */
    suspend fun sendNow(id: String): Result<Unit> =
        lock.withLock {
            entries.find(id)?.let { entries.shown(id, holds.sendNow(it)) }
                ?: dropped.value.missing(id, Unit)
        }

    /**
     * Takes the next step of each message that needs no user, as after the app was closed or
     * offline. It sends what is due, asks the server again about a message the user took back or
     * wanted sent at once, and forgets a held message once its hold is over. A failed send that
     * may have gone is looked up, so [offers] names only messages the server does not have.
     */
    suspend fun resume() {
        entries.all().forEach { listed ->
            lock.withLock {
                val entry = entries.find(listed.id) ?: return@withLock
                step(entry, entry.due <= now(), sends, holds, reminding)
                // The app ended before Undo could open the draft, so the device keeps what the server never got.
                val stopped = entry.held == null && holds.takenBack(entry.id) == SendCancel.Stopped
                if (stopped && entry.id !in undos) drafts.keep(entry.draft)
            }
        }
    }

    /**
     * The messages that need the user and were not offered before in this process, to offer now.
     * That includes one a [resume] could not send, which had nobody to tell, and one that went but
     * whose reminder could not be set.
     */
    suspend fun offers(): List<OutboxEntry> = lock.withLock { entries.unoffered() }

    /** How many of [accountId]'s messages only this device holds, so removing the account would lose them. */
    suspend fun unsentCount(accountId: String): Int = entries.unsent(accountId).size

    /** Drops [accountId]'s messages, as when the account is removed. */
    suspend fun forget(accountId: String) {
        lock.withLock {
            val lost = entries.unsent(accountId).map { it.id }
            entries.removeIf { it.draft.accountId == accountId }
            dropped.update { it + lost }
        }
    }

    /** Whether a message waits for the server to answer, so a background run should try again. */
    suspend fun waiting(): Boolean = entries.all().any { it.awaitsServer }
}

/** Waits until no message is on its way to the server, as before an account's credentials go. */
internal suspend fun MailOutbox.settle(): Unit = lock.withLock {}

/**
 * What [entry] needs without the user, [due] once its time has come, done through [sends], [holds],
 * and [reminding].
 */
private suspend fun step(
    entry: OutboxEntry,
    due: Boolean,
    sends: OutboxSends,
    holds: OutboxHolds,
    reminding: OutboxReminders,
) {
    when {
        entry.onlyReminds -> reminding.leave(entry)
        entry.mayHaveGone -> sends.confirm(entry)
        entry.problem != null -> Unit
        entry.withdrawn -> holds.withdraw(entry)
        entry.held != null -> holds.resume(entry)
        due -> sends.deliver(entry, holdUntil = null)
    }
}

/** What sending the missing message [id] gives: it [went], unless it is one of these, which never did. */
private fun <T> Set<String>.missing(
    id: String,
    went: T,
): Result<T> = if (id in this) Result.failure(SendException(SendFailure.AccountRemoved)) else Result.success(went)

private suspend fun OutboxEntries.unsent(accountId: String): List<OutboxEntry> =
    all().filter { it.draft.accountId == accountId && it.onlyOnDevice }

private val BACKGROUND_DELAY = 30.seconds

@OptIn(ExperimentalUuidApi::class)
internal fun newOutboxId(): String = Uuid.random().toString()
