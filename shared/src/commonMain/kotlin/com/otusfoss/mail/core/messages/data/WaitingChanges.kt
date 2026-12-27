package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.CoroutineContext

/**
 * Every login's changes that wait for the server, in [store], or in memory without one. A change is
 * saved as it arrives, also while its login is sending, and one rewrite of the store saves all that
 * arrived since the last one. Until a send takes them, new changes gather in [ChangeRound]s, which
 * go out one after another. The queue's login lock keeps a login to one [take] and [settle] at a time.
 */
internal class WaitingChanges(
    private val store: DeviceStore<String, Map<String, JsonObject>>?,
    private val io: CoroutineContext,
) {
    // Every login's changes share one store value, so its read and rewrite happen one at a time.
    private val storeLock = Mutex()
    private var memory = emptyMap<String, Map<String, JsonObject>>()

    // What earlier sends left waiting, while the store holds newer rounds merged into it.
    private var left = emptyMap<String, Map<String, JsonObject>>()

    // Guards the rounds for a moment, so a change joins one while the store is being written.
    private val roundsLock = Mutex()

    /** Each login's rounds without an answer, oldest first. */
    private var rounds = emptyMap<String, List<ChangeRound>>()

    // Rounds a send left waiting, whose callers may still hear that a later send was refused.
    private var unsent = emptyMap<String, List<ChangeRound>>()

    /** Adds [patches] to a round of [loginId] and returns that round once they are saved. */
    suspend fun add(
        loginId: String,
        patches: Map<String, JsonObject>,
    ): ChangeRound {
        val caller = currentCoroutineContext().job
        val round =
            roundsLock.withLock {
                val waiting = rounds[loginId].orEmpty()
                // Behind every earlier change of the same emails, so each one keeps its order and its own answer.
                val after = waiting.indexOfLast { round -> patches.keys.any { it in round.patches } }
                val joined = waiting.drop(after + 1).firstOrNull { it.open } ?: ChangeRound()
                if (joined !in waiting) rounds = rounds + (loginId to waiting + joined)
                joined.patches += patches
                joined.saved = false
                joined.callers += patches.keys.associateWith { caller }
                joined
            }
        // A caller that stops waiting now would leave its change in memory only.
        withContext(NonCancellable) { storeLock.withLock { save(loginId) } }
        return round
    }

    /** Closes [loginId]'s oldest round and returns it with what waited before it. The send ends in [settle]. */
    suspend fun take(loginId: String): TakenChanges =
        storeLock.withLock {
            val round = roundsLock.withLock { rounds[loginId]?.first()?.also { it.open = false } }
            save(loginId)
            val before = left[loginId] ?: of(loginId)
            TakenChanges(before.merged(round?.patches.orEmpty()), round)
        }

    /**
     * Keeps only [still] of what was [taken], and answers its round. The newest caller that still
     * waits for its turn hears that the server [refused] its email, also when its own round went out
     * earlier. The others changed the same email before, so they stay quiet and no toast shows twice.
     */
    suspend fun settle(
        loginId: String,
        taken: TakenChanges,
        still: Map<String, JsonObject>,
        refused: Set<String>,
    ) {
        storeLock.withLock {
            val later =
                roundsLock.withLock {
                    taken.round?.refused = emptySet()
                    val sent = unsent[loginId].orEmpty() + listOfNotNull(taken.round)
                    refused.forEach { id -> sent.lastOrNull { it.awaits(id) }?.refuse(id) }
                    sent.forEach { it.callers.keys.retainAll(still.keys) }
                    val waiting = sent.filter { it.callers.keys.any(it::awaits) }
                    unsent = if (waiting.isEmpty()) unsent - loginId else unsent + (loginId to waiting)
                    val others = rounds[loginId].orEmpty().filter { it !== taken.round }
                    rounds = if (others.isEmpty()) rounds - loginId else rounds + (loginId to others)
                    others.map { it.patches.toMap() }
                }
            left = if (later.isEmpty()) left - loginId else left + (loginId to still)
            // When nothing went, the store already holds it all.
            if (still.size == taken.waiting.size) return
            write(loginId, later.fold(still) { all, patches -> all.merged(patches) })
        }
    }

    /** Drops all of [loginId]'s changes and answers its rounds as refused. */
    suspend fun drop(loginId: String) {
        storeLock.withLock {
            roundsLock.withLock {
                rounds[loginId].orEmpty().forEach { it.refused = it.patches.keys.toSet() }
                rounds = rounds - loginId
                unsent = unsent - loginId
            }
            left = left - loginId
            write(loginId, emptyMap())
        }
    }

    suspend fun of(loginId: String): Map<String, JsonObject> = saved()[loginId].orEmpty()

    suspend fun logins(): Set<String> = saved().keys

    /** How many of [loginId]'s rounds still wait for their first answer. */
    suspend fun unanswered(loginId: String): Int = roundsLock.withLock { rounds[loginId].orEmpty().size }

    /** Rewrites what waits for [loginId], in the order it was made, when a round gained changes since the last time. */
    private suspend fun save(loginId: String) {
        val waiting =
            roundsLock.withLock {
                val all = rounds[loginId].orEmpty()
                if (all.all { it.saved }) return
                all.map { it to it.patches.toMap() }
            }
        val before = left[loginId] ?: of(loginId)
        left = left + (loginId to before)
        write(loginId, waiting.fold(before) { all, (_, patches) -> all.merged(patches) })
        roundsLock.withLock {
            waiting.forEach { (round, patches) -> round.saved = patches.size == round.patches.size }
        }
    }

    private suspend fun saved(): Map<String, Map<String, JsonObject>> =
        store?.let { withContext(io) { it.read() } } ?: memory

    private suspend fun write(
        loginId: String,
        changes: Map<String, JsonObject>,
    ) {
        val all = saved() - loginId + if (changes.isEmpty()) emptyMap() else mapOf(loginId to changes)
        memory = all
        store?.let { saving -> withContext(io) { saving.write(all) } }
    }
}

/**
 * Changes of a login that go to the server together, at most one per email. A second change of an
 * email waits for the next round, so the server can refuse one and take the other.
 */
internal class ChangeRound {
    val patches = mutableMapOf<String, JsonObject>()

    /** Whether more changes can still join. */
    var open = true

    /** Whether the store holds all of [patches]. */
    var saved = false

    /** Who made the change of each email that has no answer yet. */
    val callers = mutableMapOf<String, Job>()

    /** The emails whose change the server refused; null until a send took the round and finished. */
    var refused: Set<String>? = null

    /** Whether the caller that changed email [id] still waits to hear about it. */
    fun awaits(id: String): Boolean = callers[id]?.isActive == true

    fun refuse(id: String) {
        refused = refused.orEmpty() + id
    }
}

/** All that a send takes to the server: the [round] it answers, if any, on top of what waited before. */
internal class TakenChanges(
    val waiting: Map<String, JsonObject>,
    val round: ChangeRound?,
) {
    /** The changes that no send has answered yet. */
    val fresh: Map<String, JsonObject> get() = round?.patches.orEmpty()
}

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
