package com.otusfoss.mail.core.messages.domain

import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.core.storage.TextCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Each login's count in [RefusedMoves], written at once, since a refusal can come in a background run. */
object RefusedMoveStore : StoreSpec<String, Int>(
    "refused_moves",
    TextCodec.Text,
    TextCodec({ it.toString() }, String::toIntOrNull),
    commit = true,
)

/** The messages each login's refused moves left where they were, which the user was not told of yet. */
class RefusedMoves(
    private val store: DeviceStore<String, Int>,
) {
    private val lock = Mutex()
    private val added = MutableStateFlow(0)

    /** Emits at once, and again after each [add]. */
    val arrivals: StateFlow<Int> = added

    suspend fun add(
        loginId: String,
        messages: Int,
    ) {
        lock.withLock { store.update { it + (loginId to (it[loginId] ?: 0) + messages) } }
        added.update { it + 1 }
    }

    /** How many there are to tell of, which are then forgotten. */
    suspend fun take(): Int =
        lock.withLock {
            store
                .read()
                .values
                .sum()
                .also { if (it > 0) store.write(emptyMap()) }
        }
}
