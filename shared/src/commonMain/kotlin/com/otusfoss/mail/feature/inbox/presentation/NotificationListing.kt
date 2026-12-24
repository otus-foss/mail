package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.snapshotFlow
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.listing
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.isAbout
import kotlinx.coroutines.flow.first

/**
 * The row that lists the email [emailId] of [loginId], as a tapped notification asks, or for mail its
 * [reminder] brought back, the row of its conversation, whose sent emails the Inbox does not list. The feed goes
 * back to the page's own mail and loads again. A row the device already has comes as soon as [busy]
 * ends, without waiting for the server, unless a filter is on, whose answer may still take the row
 * away. Null when the message left every inbox or was deleted meanwhile, when a filter hides it, and
 * when the load failed, which leaves an [InboxFeedState.notice].
 */
suspend fun InboxFeedState.openListing(
    loginId: String,
    emailId: String,
    reminder: Reminder?,
    busy: () -> Boolean,
): MailMessage? {
    val row = { messages.listing(loginId, emailId) ?: reminder?.let { messages.firstOrNull(it::isAbout) } }
    show(null)
    refresh()
    snapshotFlow { !busy() && (!loading || (showsOwnMail && row() != null)) }.first { it }
    return row()
}

/** The notice when the message a notification names has left every inbox. */
const val LEFT_INBOX_NOTICE = "This message is no longer in your inbox"
