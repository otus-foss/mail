package com.otusfoss.mail.core.messages.domain

import kotlin.time.Instant

/** Asks the server whether anyone replied to a sent mail. */
fun interface ReplyLookup {
    suspend fun find(reminder: ReplyReminder): ReplyFinding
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
 * Whether [reply] answers the mail this reminder is for. It must come from a person other than the
 * user, whose addresses are [own]. It also arrived in the mail's thread after the mail went out, or
 * names the mail's Message-ID, which holds even when the device's clock is ahead of the server's.
 */
fun ReplyReminder.isAnsweredBy(
    reply: PossibleReply,
    own: OwnAddresses,
): Boolean {
    val fromSomeoneElse = reply.sender.isNotBlank() && !own.isMineAnywhere(reply.sender)
    val followsInThread = reply.inThread && reply.receivedAt > sentAt
    return fromSomeoneElse && !reply.automatic && (followsInThread || messageId in reply.answers)
}
