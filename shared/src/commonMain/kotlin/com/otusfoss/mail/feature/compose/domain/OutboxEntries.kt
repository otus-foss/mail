package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.storage.DeviceStore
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
        return withContext(io) {
            val values = saved.read()
            val text = values[OutboxStore.ENTRIES.key]
            val entries = OutboxStore.ENTRIES.of(values)
            // Saving over messages that no longer read would lose them, so they are set aside first,
            // under a key of their own, beside any set aside before.
            if (text != null && entries == null) {
                val aside = OutboxStore.unreadableKeys().first { it !in values }
                saved.write(values - OutboxStore.ENTRIES.key + (aside to text))
            }
            entries.orEmpty()
        }
    }

    suspend fun save(entries: List<OutboxEntry>) {
        memory = entries
        val saved = store ?: return
        withContext(io) { saved.update { it + OutboxStore.ENTRIES.entry(entries) } }
    }

    suspend fun find(id: String): OutboxEntry? = all().firstOrNull { it.id == id }

    suspend fun add(entry: OutboxEntry) = save(all() + entry)

    suspend fun replace(entry: OutboxEntry) = save(all().map { if (it.id == entry.id) entry else it })

    suspend fun remove(id: String) = removeIf { it.id == id }

    suspend fun removeIf(predicate: (OutboxEntry) -> Boolean) = save(all().filterNot(predicate))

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

/** Keeps [entry] with [problem], for the user. */
internal suspend fun OutboxEntries.fail(
    entry: OutboxEntry,
    problem: OutboxProblem,
) = replace(entry.copy(problem = problem))
