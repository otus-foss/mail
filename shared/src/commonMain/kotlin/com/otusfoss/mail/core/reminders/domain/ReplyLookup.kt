package com.otusfoss.mail.core.reminders.domain

import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlin.time.Instant

/** Asks the server whether anyone replied to the sent mail that waits for a reply. */
fun interface ReplyLookup {
    suspend fun find(
        mail: MessageKey,
        reason: ReminderReason.NoReply,
    ): ReplyFinding

    /** [find] for each mail of the login [loginId] in [waiting], which may ask about them together. */
    suspend fun findAll(
        loginId: String,
        waiting: Map<MessageKey, ReminderReason.NoReply>,
    ): Map<MessageKey, ReplyFinding> = waiting.mapValues { (mail, reason) -> find(mail, reason) }
}

/** What the server says of the replies to a sent mail. */
enum class ReplyFinding {
    Replied,
    NoReply,

    /** The mail is a draft again or was deleted, so nothing waits for a reply. */
    Gone,

    /** The server could not be asked. This does not mean that nobody replied. */
    Unknown,
}

/**
 * What tells whether a message answers a sent mail: who sent it and when it arrived, whether it is
 * [inThread] with the mail, the Message-IDs it [answers], and whether it is [automatic], such as an
 * out-of-office reply or a delivery report.
 */
data class PossibleReply(
    val sender: String,
    val receivedAt: Instant,
    val inThread: Boolean,
    val answers: List<String>,
    val automatic: Boolean,
)

/**
 * Whether [reply] answers the mail that waits for this reason, unless the user wrote it. It arrived
 * in the mail's thread after the mail went out, or names the mail's Message-ID, which holds even
 * when the device's clock is ahead of the server's.
 */
fun ReminderReason.NoReply.mayBeAnsweredBy(reply: PossibleReply): Boolean {
    val followsInThread = reply.inThread && reply.receivedAt > sentAt
    return reply.sender.isNotBlank() && !reply.automatic && (followsInThread || messageId in reply.answers)
}
