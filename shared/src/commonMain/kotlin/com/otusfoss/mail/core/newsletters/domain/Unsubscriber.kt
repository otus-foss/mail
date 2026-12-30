package com.otusfoss.mail.core.newsletters.domain

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.Unsubscribe

/** What unsubscribing did. */
sealed interface UnsubscribeResult {
    /** The app sent the list's request, as mail or as a one-click POST the list accepted. */
    data object Done : UnsubscribeResult

    /** The list takes no request from the app, or refused it; the user finishes at [url]. */
    data class OpenLink(
        val url: String,
    ) : UnsubscribeResult

    data object Failed : UnsubscribeResult
}

/** Leaves the mailing list a message came from. */
fun interface Unsubscriber {
    suspend fun unsubscribe(
        message: MailMessage,
        how: Unsubscribe,
    ): UnsubscribeResult
}
