package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.testing.MethodCall
import io.ktor.http.Url
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Duration

/**
 * One pass of [ahead] that is cut off after [length], as the user cuts one. Each request takes
 * [cost] of that, on the harness's time, and so does each try to reach a server that is down.
 */
internal suspend fun AheadHarness.passFor(
    ahead: DatesAhead,
    length: Duration,
    cost: (List<MethodCall>) -> Duration,
) = coroutineScope {
    var left = length
    val over = CompletableDeferred<Unit>()

    suspend fun spend(taken: Duration) {
        val spent = minOf(taken, left)
        left -= spent
        time += spent
        if (spent < taken) {
            over.complete(Unit)
            awaitCancellation()
        }
    }
    server.before = { spend(cost(it)) }
    server.reaching = { host -> if (host in server.down) spend(cost(emptyList())) }
    val pass = launch { ahead.pass() }
    pass.invokeOnCompletion { over.complete(Unit) }
    over.await()
    pass.cancelAndJoin()
    server.before = {}
    server.reaching = {}
}

/** The host [BOB]'s server has. */
internal val BOB_HOST = Url(BOB.sessionUrl).host
