package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.core.storage.readSettingAside
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * The outbox's messages in [store], read and written on [io]; without a store they last as long as
 * the process. It also knows which messages the user was offered in this process.
 */
internal class OutboxEntries(
    private val store: DeviceStore<String, String>?,
    private val io: CoroutineContext,
) {
    private var memory = emptyList<OutboxEntry>()

    // Messages already offered to the user, so a recreated screen does not offer them twice.
    private var offered = emptySet<String>()

    suspend fun all(): List<OutboxEntry> {
        val saved = store ?: return memory
        return withContext(io) { saved.readSettingAside(OutboxStore.ENTRIES).orEmpty() }
    }

    suspend fun find(id: String): OutboxEntry? = all().firstOrNull { it.id == id }

    // Undo writes while a send holds the outbox, so each change reads and writes in one turn.
    private val writing = Mutex()

    /** Replaces the entry with [entry]'s id. One taken back stays so: a send that started before writes too. */
    suspend fun replace(entry: OutboxEntry) =
        change { all ->
            all.map { if (it.id == entry.id) entry.copy(withdrawn = entry.withdrawn || it.withdrawn) else it }
        }

    suspend fun remove(id: String) = removeIf { it.id == id }

    suspend fun removeIf(predicate: (OutboxEntry) -> Boolean) = change { it.filterNot(predicate) }

    /**
     * Replaces the messages with what [edit] makes of them, and saves that. With [mustStore], false
     * when it could not be stored, which leaves the saved messages as they were. Other changes go on
     * unchecked, so a device whose store fails still sends.
     */
    suspend fun change(
        mustStore: Boolean = false,
        edit: (List<OutboxEntry>) -> List<OutboxEntry>,
    ): Boolean =
        writing.withLock {
            val entries = edit(all())
            memory = entries
            val saved = store ?: return@withLock true
            withContext(io) {
                val values = saved.read() + OutboxStore.ENTRIES.entry(entries)
                if (mustStore) return@withContext saved.commit(values)
                saved.write(values)
                true
            }
        }

    /** Drops what failed of [entry], which the user sent again, so it may be offered anew. */
    suspend fun retrying(entry: OutboxEntry) {
        if (entry.problem == null) return
        offered = offered - entry.id
        replace(entry.copy(problem = null))
    }

    /**
     * [result] of a step on message [id] whose caller shows its failure. A message that failure
     * left for the user counts as offered, since that caller tells them.
     */
    suspend fun <T> shown(
        id: String,
        result: Result<T>,
    ): Result<T> {
        if (result.isFailure && find(id)?.problem != null) offer(id)
        return result
    }

    /** Counts message [id] as offered, since the caller tells the user what is left of it. */
    fun offer(id: String) {
        offered = offered + id
    }

    /**
     * The messages that need the user and were not offered before in this process, now offered:
     * those with a problem, and those whose reminder could not be set. One that may have gone waits
     * for its lookup first.
     */
    suspend fun unoffered(): List<OutboxEntry> {
        val found =
            all().filter { ((it.problem != null && !it.mayHaveGone) || it.onlyReminds) && it.id !in offered }
        offered = offered + found.map { it.id }
        return found
    }
}

internal suspend fun OutboxEntries.add(entry: OutboxEntry) = change { it + entry }

/** Has message [id], if no send of it started, replace the copy [emailId] of the draft [deviceDraftId]. */
internal suspend fun OutboxEntries.replaceCopy(
    id: String,
    emailId: String?,
    deviceDraftId: String?,
) {
    val entry = find(id)?.takeUnless { it.attempted } ?: return
    replace(entry.copy(draft = entry.draft.copy(emailId = emailId), deviceDraftId = deviceDraftId))
}

/** Marks message [id] as taken back, whatever else a send under way writes of it; false when not stored. */
internal suspend fun OutboxEntries.withdraw(id: String): Boolean =
    change(mustStore = true) { all -> all.map { if (it.id == id) it.copy(withdrawn = true) else it } }

/** Keeps [entry] with [problem], for the user. */
internal suspend fun OutboxEntries.fail(
    entry: OutboxEntry,
    problem: OutboxProblem,
) = replace(entry.copy(problem = problem))
