package com.otusfoss.mail.app

import com.otusfoss.core.accounts.domain.AccountRepository
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeAccount
import com.otusfoss.mail.feature.compose.presentation.SignaturesState
import com.otusfoss.mail.feature.contacts.presentation.ContactSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async

/**
 * What a recreated screen, as after a rotation, shares with the one before it, whose saves, Undo, or
 * account removal may still run. One per [MailServices].
 */
internal class KeptStates(
    private val services: MailServices,
) {
    val templates by lazy { TemplatesState(services.stores.templates) }

    /** One queue and lock, so an earlier screen's save cannot drop a later change. */
    val contactSync by lazy { ContactSync(services.contacts, services.stores.contacts, services.work) }

    private var composeAccounts: () -> List<ComposeAccount> = { emptyList() }
    private val signatureState by lazy {
        SignaturesState(services.drafts, services.identities, services.pickers.signatureImages, services.work) {
            composeAccounts()
        }
    }

    /** Every address's signature, listed for the [accounts] of the screen that asks. */
    fun signatures(accounts: () -> List<ComposeAccount>): SignaturesState {
        composeAccounts = accounts
        return signatureState
    }

    /** A removal ended after the screen that asked for it had gone. */
    val removalsLeft = ServerChanges()

    /** The accounts, whose confirmed removal finishes though the screen that asked for it goes. */
    val accounts: AccountRepository by lazy {
        KeptRemovals(services.accounts, services.work, removalsLeft::changed)
    }
}

/** Removes accounts in [work]; [left] runs when a removal ends that its caller no longer waits for. */
private class KeptRemovals(
    private val accounts: AccountRepository,
    private val work: CoroutineScope,
    private val left: () -> Unit,
) : AccountRepository by accounts {
    override suspend fun remove(id: String) {
        val removal = work.async { accounts.remove(id) }
        try {
            removal.await()
        } catch (expected: CancellationException) {
            removal.invokeOnCompletion { left() }
            throw expected
        }
    }
}
