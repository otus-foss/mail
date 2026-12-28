package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Instant
import kotlin.time.TimeSource

/**
 * Asks the server about the calendar files that records still wait for, and keeps what it read in
 * them. A file the server could not be asked about stays waiting for a later [retry], which asks
 * for it after the others, see [Doubts]. One it cannot read [MOST_TRIES] times waits for the next
 * launch. Nothing is asked or kept while the switch is off, also when it is turned off meanwhile.
 * [found] gets the records that changed, while their account is held.
 */
internal class DateFiles(
    private val records: DateRecords,
    private val server: JmapCalendarFiles,
    private val enabled: () -> Boolean = { true },
    private val found: suspend (loginId: String, records: Map<String, DateRecord>) -> Unit,
    time: TimeSource = TimeSource.Monotonic,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private val waiting = MutableStateFlow(emptySet<MessageKey>())
    private val tries = MutableStateFlow(emptyMap<MessageKey, Int>())
    private val retrying = Mutex()
    private val turns = Turns<String>()
    private val doubts = Doubts(time)

    /** Takes note of which of these records of [loginId] wait for their file. */
    fun note(
        loginId: String,
        records: Map<String, DateRecord>,
    ) {
        if (records.isEmpty()) return
        val (waits, done) =
            records.entries
                .map { MessageKey(loginId, it.key) to it.value.awaitsFile }
                .partition { it.second }
        waiting.update { keys -> keys - done.map { it.first }.toSet() + waits.map { it.first } }
    }

    /**
     * Asks again about every file still waiting, one login after the other, the one whose last turn
     * lies longest back first.
     */
    suspend fun retry() =
        retrying.withLock {
            if (!enabled()) return@withLock
            waiting.value
                .filter { (tries.value[it] ?: 0) < MOST_TRIES }
                .groupBy({ it.loginId }, { it.emailId })
                .entries
                .sortedBy { turns.rank(it.key) }
                .forEach { (loginId, ids) ->
                    turns.take(listOf(loginId))
                    read(loginId, ids)
                }
        }

    /** Asks about the files of those [ids] whose record waits. A failure leaves them waiting. */
    suspend fun read(
        loginId: String,
        ids: Collection<String>,
    ) {
        try {
            doubts.requests(loginId, ids.toList(), MAILS_PER_STEP).forEach { step ->
                doubts.noting(loginId, step, { server.answering(loginId) }) {
                    doubts.timing(loginId, step) { ask(loginId, step) }
                }
            }
        } catch (expected: CancellationException) {
            currentCoroutineContext().ensureActive()
        } catch (expected: Exception) {
            // The server, the cache or the logins cannot be read now.
        }
    }

    fun forget(loginId: String) {
        waiting.update { keys -> keys.filterNot { it.loginId == loginId }.toSet() }
        tries.update { counts -> counts.filterKeys { it.loginId != loginId } }
    }

    private suspend fun ask(
        loginId: String,
        ids: List<String>,
    ) {
        val pending = records.awaitingFiles(loginId, ids)
        waiting.update { keys -> keys - ids.filterNot { it in pending }.map { MessageKey(loginId, it) }.toSet() }
        val blobs = pending.mapNotNull { (id, record) -> record.file?.let { id to it.blobId } }.toMap()
        if (blobs.isEmpty() || !enabled()) return
        val parsed = server.parse(loginId, blobs)?.takeIf { enabled() } ?: return
        // When several files were asked about and none read, the server is at fault rather than one.
        if (parsed.found.isNotEmpty() || blobs.size == 1) count(parsed.unreadable.map { MessageKey(loginId, it) })
        val zone = zone()
        val read =
            parsed.found.mapValues { (id, file) ->
                val arrived = Instant.fromEpochMilliseconds(pending.getValue(id).arrived).toLocalDateTime(zone).date
                fileDates(file, arrived, zone)
            }
        // What shows now would be gone after a restart, so what could not be saved is asked about again.
        if (!records.addFiles(loginId, read) { found(loginId, it) }) {
            val unsaved = read.keys.map { MessageKey(loginId, it) }
            waiting.update { keys -> keys + unsaved }
            count(unsaved)
        }
    }

    private fun count(failed: List<MessageKey>) =
        tries.update { counts -> counts + failed.map { it to (counts[it] ?: 0) + 1 } }

    private companion object {
        const val MOST_TRIES = 3

        /** How many mails' files are asked about at once, in one request, before their records are kept. */
        const val MAILS_PER_STEP = JmapCalendarFiles.FILES_PER_REQUEST
    }
}
