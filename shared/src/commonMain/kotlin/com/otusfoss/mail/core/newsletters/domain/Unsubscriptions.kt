package com.otusfoss.mail.core.newsletters.domain

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.core.storage.TextCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * How long after an unsubscribe a list may still send before it counts as subscribed again. Lists
 * in the US have ten business days to stop (CAN-SPAM), which two calendar weeks cover.
 */
val UNSUBSCRIBE_GRACE = 14.days

/**
 * The newsletters the user left. [requesting] shows as left while the request waits for its Undo
 * toast or the list's answer; [confirmed] holds when each request went out.
 */
data class LeftNewsletters(
    val requesting: Set<SubscriptionKey> = emptySet(),
    val confirmed: Map<SubscriptionKey, Instant> = emptyMap(),
) {
    /** Whether [key], whose newest mail arrived at [newest], still counts as left. */
    fun covers(
        key: SubscriptionKey,
        newest: Instant,
    ): Boolean {
        val left = confirmed[key] ?: confirmed[key.withoutSite]
        return key in requesting || left?.let { newest <= it + UNSUBSCRIBE_GRACE } == true
    }
}

/** When each unsubscribe request went out, which survives the app closing. */
object UnsubscribedStore : StoreSpec<SubscriptionKey, Instant>(
    "unsubscribed",
    TextCodec.json(SubscriptionKey.serializer(), Json),
    TextCodec(
        { it.toEpochMilliseconds().toString() },
        { it.toLongOrNull()?.let(Instant::fromEpochMilliseconds) },
    ),
    commit = true,
)

/** Keeps [LeftNewsletters]: requests while the process runs, confirmed ones in [store]. */
class Unsubscriptions(
    private val store: DeviceStore<SubscriptionKey, Instant> = DeviceStore(InMemoryStringMapStore(), UnsubscribedStore),
    private val clock: Clock = Clock.System,
) {
    private val state = MutableStateFlow(LeftNewsletters(confirmed = store.read()))
    val left: StateFlow<LeftNewsletters> = state.asStateFlow()

    fun requesting(key: SubscriptionKey) = state.update { it.copy(requesting = it.requesting + key) }

    /** The request was undone or failed, so [key] is subscribed as before. */
    fun cancelled(key: SubscriptionKey) = state.update { it.copy(requesting = it.requesting - key) }

    /** The list took the request. One whose account was removed since stores nothing. */
    fun confirmed(key: SubscriptionKey) {
        if (key !in state.value.requesting) return
        store.update { it + (key to clock.now()) }
        state.update { LeftNewsletters(it.requesting - key, store.read()) }
    }

    /** Drops what [accountId] left and its requests still out, when the account is removed. */
    fun forget(accountId: String) {
        store.update { saved -> saved.filterKeys { it.accountId != accountId } }
        state.update { left ->
            LeftNewsletters(left.requesting.filter { it.accountId != accountId }.toSet(), store.read())
        }
    }

    /** Reads the store again, as after an account was removed. */
    fun reload() = state.update { it.copy(confirmed = store.read()) }
}
