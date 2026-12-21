package com.otusfoss.mail.core.remoteimages.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The scheduler of a platform without one of its own, as on iOS: runs [action] in [scope] at the
 * time [wake] last asked for, while the process lives. A newer time replaces the waiting one, and
 * null stops it; wakes may come from any thread.
 */
class PrefetchTimer(
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    private val action: () -> Unit,
) {
    private val waiting = MutableStateFlow<Job?>(null)

    fun wake(at: Instant?) {
        val next = at?.let { due -> scope.launch(start = CoroutineStart.LAZY) { runAt(due) } }
        waiting.getAndUpdate { next }?.cancel()
        next?.start()
    }

    private suspend fun runAt(due: Instant) {
        delay(due - clock.now())
        action()
    }
}
