package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.SendIdentity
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

/** What [load] gives for each account's id, asked at the same time, in the accounts' order. */
internal suspend fun <T> List<ComposeAccount>.loadEach(load: suspend (String) -> T): List<T> =
    coroutineScope { map { async { load(it.id) } }.awaitAll() }
