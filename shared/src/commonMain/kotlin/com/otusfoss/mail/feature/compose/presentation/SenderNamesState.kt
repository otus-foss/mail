package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.domain.SendIdentityKey
import com.otusfoss.mail.feature.compose.domain.SenderNameRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

/**
 * The name in the From header of each identity's mail, for Settings › Email accounts. A change
 * shows at once and saves to the server; a refused save puts the old name back and shows a toast.
 */
class SenderNamesState(
    private val drafts: DraftRepository,
    private val repository: SenderNameRepository,
    private val toasts: ToastState,
    private val scope: CoroutineScope,
    private val accountIds: () -> List<String>,
) {
    var identities by mutableStateOf<List<SendIdentity>>(emptyList())
        private set

    fun load() {
        scope.launch { identities = accountIds().map { async { drafts.identities(it) } }.awaitAll().flatten() }
    }

    fun identities(accountId: String): List<SendIdentity> = identities.filter { it.accountId == accountId }

    fun save(
        identity: SendIdentity,
        name: String,
    ) {
        val wanted = name.trim()
        if (wanted == identity.name) return
        rename(identity.key, wanted)
        scope.launch {
            if (repository.save(identity, wanted).isFailure) {
                rename(identity.key, identity.name)
                toasts.show(ToastMessage(SAVE_FAILURE))
            }
        }
    }

    private fun rename(
        key: SendIdentityKey,
        name: String,
    ) {
        identities =
            identities.map {
                if (it.key == key) it.copy(sender = it.sender.copy(name = name.ifEmpty { it.sender.address })) else it
            }
    }
}

/** The identity's own name, or empty when it has none; `Identity/get` loading puts the address in its place. */
internal val SendIdentity.name: String
    get() = sender.name.takeIf { it != sender.address }.orEmpty()

private const val SAVE_FAILURE = "Couldn't save the name"
