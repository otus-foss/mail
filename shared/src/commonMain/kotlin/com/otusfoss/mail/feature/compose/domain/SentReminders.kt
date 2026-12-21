package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.messages.domain.SentMessage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The reminders of the messages an outbox sent, for the pages that show or change them. Each step
 * takes the outbox's [lock], so a send never changes a message in [entries] at the same time.
 */
class SentReminders internal constructor(
    private val lock: Mutex,
    private val entries: OutboxEntries,
    private val reminding: OutboxReminders,
) {
    /**
     * Whether the reminder of message [id] is set, or it asked for none; one still to set is tried
     * again first. The caller shows that it could not be set, so [MailOutbox.offers] leaves it out.
     */
    suspend fun set(id: String): Boolean =
        lock.withLock {
            val entry = entries.find(id)
            if (entry?.reminder != null) reminding.retry(entry)
            val done = entries.find(id)?.reminder == null
            if (!done) entries.offer(id)
            done
        }

    /** How long [message], which the server holds, waits for a reply; null when it asked for no reminder. */
    suspend fun replyWait(message: SentMessage): ReplyWait? = lock.withLock { reminding.find(message)?.wait }

    /** Drops the reminder of [message], whose send was canceled. */
    suspend fun forget(message: SentMessage) = lock.withLock { reminding.forget(message) }
}
