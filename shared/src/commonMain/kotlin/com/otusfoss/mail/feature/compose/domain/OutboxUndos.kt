package com.otusfoss.mail.feature.compose.domain

import kotlin.time.Instant

/**
 * Keeps each Undo in the outbox as it is tapped, without waiting for a send under way, so a message
 * taken back does not go even when the app ends before [MailOutbox.cancel] has the server's answer.
 */
class OutboxUndos internal constructor(
    private val entries: OutboxEntries,
    private val wake: (Instant) -> Unit,
    private val now: () -> Instant,
) {
    // Messages whose Undo ran in this process, so their draft is on a page or about to be.
    private var ids = emptySet<String>()

    operator fun contains(id: String): Boolean = id in ids

    /** False when the Undo could not be stored, so the message still goes. */
    suspend fun keep(id: String): Boolean {
        ids = ids + id
        val kept = entries.withdraw(id)
        if (kept) wake(now()) else ids = ids - id
        return kept
    }
}
