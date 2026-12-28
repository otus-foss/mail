package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Loads the next page of a list. A list asks again for as long as its end is in view, so after pages
 * that failed and added no rows, such as offline, the next one waits first, longer each time. The
 * first [FAILED_PAGES_AT_ONCE] in a row do not make it wait, since a list that shows no rows says so
 * after them. The wait ends early on [askNow] and when [networkReturns] counts up. Where the device
 * does not tell that, as when it is null, each wait is the shortest one.
 */
internal class NextPage(
    private val source: MailSource,
    networkReturns: StateFlow<Int>? = null,
) {
    private val asks = MutableStateFlow(0)
    private val signals = listOfNotNull(asks, networkReturns)
    private val longest = if (networkReturns == null) SHORTEST_WAIT else LONGEST_WAIT
    private var seen = signals.map { it.value }
    private var failed = 0
    private var last = 0
    private var lastShown = 0

    /** The user came back to the end of the list, so a page that failed is asked for again at once. */
    fun askNow() = asks.update { it + 1 }

    /** The page after the [shown] rows, for [load]. Any load since the last page, such as a refresh, ends the waits. */
    suspend fun load(
        load: FeedLoad,
        shown: Int,
    ): InboxSnapshot {
        if (load.number != last + 1 || shown > lastShown) failed = 0
        last = load.number
        lastShown = shown
        if (failed >= FAILED_PAGES_AT_ONCE && signalWithin(wait())) failed = 0
        // Read before the request, so a network that comes back while it fails is not missed.
        seen = signals.map { it.value }
        val page = source.more(load.scope, load.query)
        failed = if (page.unavailable.isEmpty()) 0 else failed + 1
        return page
    }

    private fun wait(): Duration =
        minOf(
            longest,
            SHORTEST_WAIT * (1 shl minOf(failed - FAILED_PAGES_AT_ONCE, MOST_DOUBLINGS)),
        )

    private suspend fun signalWithin(wait: Duration): Boolean {
        val changes = signals.zip(seen) { signal, before -> signal.filter { it != before } }
        return withTimeoutOrNull(wait) { changes.merge().first() } != null
    }

    companion object {
        const val FAILED_PAGES_AT_ONCE = 3
        val SHORTEST_WAIT = 1.seconds
        val LONGEST_WAIT = 30.seconds

        /** Enough to reach the longest wait. */
        private const val MOST_DOUBLINGS = 5
    }
}
