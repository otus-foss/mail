package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.snapshotFlow
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.listing
import kotlinx.coroutines.flow.first

/**
 * The row that lists the email [emailId] of [loginId], as a tapped notification asks: the feed goes
 * back to the page's own mail and loads again. A row the device already has comes as soon as [busy]
 * ends, without waiting for the server. Null when the loaded feed lists no such message, since it
 * left every inbox or was deleted meanwhile.
 */
suspend fun InboxFeedState.openListing(
    loginId: String,
    emailId: String,
    busy: () -> Boolean,
): MailMessage? {
    show(null)
    refresh()
    return snapshotFlow { messages.listing(loginId, emailId) to (loading to busy()) }
        .first { (row, waits) -> !waits.second && (row != null || !waits.first) }
        .first
}

/** The notice when the message a notification names has left every inbox. */
const val LEFT_INBOX_NOTICE = "This message is no longer in your inbox"
