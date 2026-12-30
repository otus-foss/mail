package com.otusfoss.mail.core.messages.domain

import com.otusfoss.mail.core.remoteimages.domain.MessageKey

/**
 * Keeps what the user attached to a draft, such as a reminder, with it. Every save stores a draft
 * as a new Email, so its id changes as the user writes.
 */
fun interface DraftFollower {
    /** The draft [from] is now [to], or was discarded for null. */
    suspend fun moved(
        from: MessageKey,
        to: MessageKey?,
    )
}
