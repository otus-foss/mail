package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.feature.compose.domain.preferredIdentity
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * The identities of [accounts]: first the ones the device kept, when it kept some for every account,
 * so the choice among them does not change when a missing account's come, and then the server's.
 */
internal fun DraftRepository.identitiesOf(accounts: List<ComposeAccount>): Flow<List<SendIdentity>> =
    flow {
        val kept = accounts.loadEach(::keptIdentities)
        if (kept.all { it.isNotEmpty() }) emit(kept.flatten())
        emit(accounts.loadEach(::identities).flatten())
    }

/**
 * The identity among [found] that this request sends from, after [chosen], the one it had before they
 * loaded again. A server can give an identity a new id, so its address finds it too. An address that
 * is gone gives way to another of its account, and only to one of another account when Write picked
 * it, not the user ([byUser]). Null keeps the address as it is.
 */
internal fun ComposeRequest.identityAmong(
    found: List<SendIdentity>,
    chosen: SendIdentity?,
    byUser: Boolean,
    recent: List<String>,
): SendIdentity? {
    val own = found.filter { it.accountId == chosen?.accountId }
    val choices = if (byUser) own else found
    val preferred = preferredIdentity(choices.map { it.sender }, recent)
    val address = chosen?.let { EmailAddressKey(it.sender.address) }
    return own.firstOrNull { it.id == chosen?.id }
        ?: own.firstOrNull { EmailAddressKey(it.sender.address) == address }
        ?: choices.firstOrNull { it.sender == preferred }
}

/** What [load] gives for each account's id, asked at the same time, in the accounts' order. */
internal suspend fun <T> List<ComposeAccount>.loadEach(load: suspend (String) -> T): List<T> =
    coroutineScope { map { async { load(it.id) } }.awaitAll() }
