package com.otusfoss.mail.feature.notifications.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.mail.feature.notifications.domain.InstantPush
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviewStore
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import com.otusfoss.mail.feature.notifications.domain.PushDeliveryStatus
import com.otusfoss.mail.feature.notifications.domain.PushDistributor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * The Notifications page: which service delivers new mail, each account's status, and what alerts
 * show, which [previewStore] keeps; null where alerts never show message content. Address choices
 * saved before they were kept per login go to the logins that own them once [accounts] loads, so
 * they keep working without reaching other logins' mail.
 */
class NotificationSettingsState(
    private val push: InstantPush,
    private val scope: CoroutineScope,
    private val previewStore: NotificationPreviewStore? = null,
    accounts: () -> List<ConnectedAccount> = { emptyList() },
) {
    val periodicChecks: Boolean get() = push.periodicChecks

    /** What alerts show, for all mail and per login and address; null where they never show message content. */
    var previews: PreviewChoices? by mutableStateOf(previewStore?.read())
        private set

    /** Saves the choice before showing it, so one the store refuses never shows as made. */
    fun choosePreviews(change: (PreviewChoices) -> PreviewChoices) {
        val store = previewStore ?: return
        // Removing an account drops its choices from the store, so a change starts from what it holds.
        val chosen = change(store.read())
        store.write(chosen)
        previews = chosen
    }

    /** Reads the choices again, after an account came or went. */
    fun reloadPreviews() {
        previews = previewStore?.read()
    }

    var distributors: List<PushDistributor> by mutableStateOf(emptyList())
        private set
    var current: PushDistributor? by mutableStateOf(null)
        private set

    /** The first run's suggestion, shown as chosen but not used until [useSuggestion]. */
    private var suggestion: PushDistributor? by mutableStateOf(null)

    /** The service shown as chosen: the one in use, or else the first run's suggestion. */
    val shown: PushDistributor? get() = current ?: suggestion

    /** Keyed by login id. */
    var statuses: Map<String, PushDeliveryStatus> by mutableStateOf(emptyMap())
        private set

    /** Choices made so far, so a load that read the saved app before a choice cannot undo it. */
    private var choices = 0

    /** Choices still being applied; until they finish, the saved app may be the old one. */
    private var applying = 0

    init {
        scope.launch { load() }
        if (previews?.unclaimed.orEmpty().isNotEmpty()) {
            scope.launch {
                // A choice no login lists is dropped, so every login's addresses must be known first.
                val known = snapshotFlow(accounts).first { all -> all.isNotEmpty() && all.none { it.addressesMissing } }
                val owners = known.associate { it.id to it.addresses }
                choosePreviews { it.claim(owners) }
            }
        }
    }

    /** Shows [distributor] as chosen without registering any account, until the user chooses. */
    fun suggest(distributor: PushDistributor?) {
        if (choices == 0) suggestion = distributor
    }

    /** Uses the suggestion, unless a service is already in use or the user chose another. */
    fun useSuggestion() {
        if (current == null) suggestion?.let(::choose)
    }

    fun choose(distributor: PushDistributor?) {
        suggestion = null
        current = distributor
        choices++
        applying++
        scope.launch {
            try {
                push.use(distributor)
            } finally {
                applying--
            }
            load()
        }
    }

    /** Reloads while the page is shown, so accounts move from connecting to instant on their own. */
    suspend fun watch() {
        while (true) {
            load()
            delay(if (PushDeliveryStatus.Connecting in statuses.values) 2.seconds else 15.seconds)
        }
    }

    private suspend fun load() {
        distributors = push.distributors()
        val choice = choices
        val saved = push.current()
        if (applying == 0 && choice == choices) current = saved
        statuses = push.statuses()
    }
}
