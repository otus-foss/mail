package com.otusfoss.mail.core.dates.presentation

import androidx.compose.runtime.mutableStateMapOf
import com.otusfoss.mail.core.dates.domain.DateLookup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation

/**
 * What the calendar said of each date. A date is asked about once per opening, however many views
 * show it, and again for a tap after that failed. A lookup runs in [scope], so it ends after its
 * view closes, and its answer stays for the next opening to start from. Only the newest lookup of a
 * date counts, since an older one can be answered later. Main thread only.
 */
internal class DateLookups(
    private val scope: CoroutineScope,
) {
    private val answers = mutableStateMapOf<DateKey, DateLookup>()
    private val running = mutableMapOf<DateKey, Deferred<DateLookup>>()
    private val openings = mutableMapOf<DateKey, Int>()

    /** How many lookups of each date began. */
    private val turns = mutableMapOf<DateKey, Int>()

    /** The last answer about [key]; Compose state. */
    operator fun get(key: DateKey): DateLookup? = answers[key]

    /** Asks with [ask] unless [key] is open already, and holds it open until cancelled. */
    suspend fun open(
        key: DateKey,
        ask: Ask,
    ) {
        val others = openings[key] ?: 0
        openings[key] = others + 1
        try {
            if (others == 0) start(key, ask)
            awaitCancellation()
        } finally {
            openings[key] = (openings[key] ?: 1) - 1
        }
    }

    /** The answer a tap on [key] goes by: the one under way, else the last, asked again when it failed. */
    suspend fun answer(
        key: DateKey,
        ask: Ask,
    ): DateLookup {
        val underWay = running[key]?.takeIf { it.isActive }
        if (underWay != null) return underWay.await()
        return answers[key]?.takeUnless { it == DateLookup.Unreachable } ?: start(key, ask).await()
    }

    /** Asks about [key] again, after something showed that the last answer no longer holds. */
    fun refresh(
        key: DateKey,
        ask: Ask,
    ) {
        start(key, ask)
    }

    /** Returns once no lookup of [key] is under way. */
    suspend fun settle(key: DateKey) {
        running[key]?.join()
    }

    fun forget(loginId: String) {
        answers.keys.filter { it.mail.loginId == loginId }.forEach { answers.remove(it) }
        turns.keys.filter { it.mail.loginId == loginId }.forEach(::nextTurn)
    }

    private fun start(
        key: DateKey,
        ask: Ask,
    ): Deferred<DateLookup> {
        val turn = nextTurn(key)
        val isNewest = { turns[key] == turn }
        return scope.async { ask(isNewest).also { if (isNewest()) answers[key] = it } }.also { running[key] = it }
    }

    private fun nextTurn(key: DateKey): Int = ((turns[key] ?: 0) + 1).also { turns[key] = it }
}

/** One lookup, which can ask whether no newer one of its date began since. */
internal typealias Ask = suspend (isNewest: () -> Boolean) -> DateLookup
