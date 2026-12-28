package com.otusfoss.mail.core.cache

import app.cash.sqldelight.Transacter
import app.cash.sqldelight.TransactionWithoutReturn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Reads of [database] that see one moment of it without waiting for a running save. A read of many
 * rows takes several queries, and Android runs even a single query again when its rows pass the
 * cursor's window, so a save can become visible in the middle. A transaction would prevent that,
 * but Android starts each one as a write, which waits for the save. So saves are counted, and a
 * read that one landed in runs again. Every save of the database must go through [save].
 */
internal class SettledReads(
    private val database: Transacter,
) {
    // A save counts as landing before its rows can be seen, and as landed once all of them can.
    private val landing = MutableStateFlow(0L)
    private val landed = MutableStateFlow(0L)

    /** Saves what [changes] does in one transaction. */
    fun save(changes: TransactionWithoutReturn.() -> Unit) {
        var ending = false
        try {
            database.transaction {
                changes()
                landing.update { it + 1 }
                ending = true
            }
        } finally {
            if (ending) landed.update { it + 1 }
        }
    }

    /** What [queries] read, all from one moment. Saves that keep landing make it wait for one. */
    fun <T> read(queries: () -> T): T {
        repeat(FREE_READS) {
            val before = landed.value
            val rows = queries()
            if (landing.value == before) return rows
        }
        return database.transactionWithResult { queries() }
    }

    private companion object {
        /** How often a read runs before it takes a transaction. */
        const val FREE_READS = 3
    }
}
