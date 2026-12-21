package com.otusfoss.mail.core.messages.domain

import kotlinx.serialization.Serializable
import kotlin.time.Instant

/**
 * A sent mail that comes back at [remindAt] unless someone replied by then. [emailId] is its copy in
 * [accountId], [messageId] the Message-ID replies name, and [recipients] everyone it went to. It
 * went out at [sentAt], or will when the server still holds it. [wait] is what the user chose, so
 * the mail can wait as long again when it is edited or sent at another time.
 */
@Serializable
data class ReplyReminder(
    val accountId: String,
    val emailId: String,
    val messageId: String?,
    val recipients: List<MailSender>,
    val sentAtMillis: Long,
    val remindAtMillis: Long,
    val wait: ReplyWait,
) {
    val sentAt: Instant get() = Instant.fromEpochMilliseconds(sentAtMillis)

    val remindAt: Instant get() = Instant.fromEpochMilliseconds(remindAtMillis)
}

/** The reminders for sent mail nobody answered yet, one per email. */
interface ReplyReminders {
    /**
     * Sets [reminder], in place of an earlier one for the same email. Setting the same one twice
     * must change nothing, since a send whose outcome was lost sets it again.
     */
    suspend fun remind(reminder: ReplyReminder): Result<Unit>

    /** The reminder set for [emailId] of [accountId], or null. */
    suspend fun find(
        accountId: String,
        emailId: String,
    ): ReplyReminder?

    /** Drops the reminder for [emailId] of [accountId], as when its send was canceled. */
    suspend fun forget(
        accountId: String,
        emailId: String,
    )
}
