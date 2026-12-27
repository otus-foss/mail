package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.domain.accountId
import com.otusfoss.mail.feature.compose.domain.addressedTo
import com.otusfoss.mail.feature.compose.domain.preferredIdentity
import com.otusfoss.mail.feature.compose.domain.startDraft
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
    // A wildcard's addresses share its identity id, so the address is what tells them apart.
    val same = own.filter { EmailAddressKey(it.sender.address) == address }
    return same.firstOrNull { it.id == chosen?.id }
        ?: same.firstOrNull()
        ?: choices.firstOrNull { it.sender == preferred }
}

/**
 * Those of [found] that Write may pick from for a draft in [accountId]. Only that account's once the
 * page [closed], and while the account the [request] names gave no answer, which is no reason to
 * send its mail from another one.
 */
internal fun DraftRepository.offered(
    found: List<SendIdentity>,
    request: ComposeRequest,
    accountId: String,
    closed: Boolean,
): List<SendIdentity> {
    val stays = closed || (request.accountId != null && identitiesMissing(accountId))
    return found.filter { !stays || it.accountId == accountId }
}

/** The addresses a catch-all identity may send this request's draft from, the likeliest first. */
internal fun ComposeRequest.aliasCandidates(origin: ComposeOrigin): List<String> =
    addressedTo().map { it.address } +
        listOfNotNull((this as? ComposeRequest.Resume)?.draft?.from?.address) +
        origin.ownAddresses +
        origin.recentFrom

/** What [load] gives for each account's id, asked at the same time, in the accounts' order. */
internal suspend fun <T> List<ComposeAccount>.loadEach(load: suspend (String) -> T): List<T> =
    coroutineScope { map { async { load(it.id) } }.awaitAll() }

/** How the draft a resumed one came from began; null for any other request. */
internal fun ComposeRequest.resumedStart(origin: ComposeOrigin): Draft? =
    (this as? ComposeRequest.Resume)?.from?.startDraft(origin.accountId, origin.ownAddresses)

/**
 * Addresses a new draft again once [found] shows more of its account's own addresses, which a page
 * opened before the sending addresses were known lacks. Recipients the user changed stay.
 */
internal fun ComposeState.readdress(
    origin: ComposeOrigin,
    found: List<SendIdentity>,
) {
    if (request is ComposeRequest.Resume || draft.to != unwritten.to || draft.cc != unwritten.cc) return
    val sending = found.filter { it.accountId == origin.accountId }.map { it.sender.address }
    val known = request.startDraft(origin.accountId, origin.ownAddresses + sending)
    unwritten = unwritten.copy(to = known.to, cc = known.cc)
    draft = draft.copy(to = known.to, cc = known.cc)
}
