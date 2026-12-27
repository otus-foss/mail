package com.otusfoss.mail.core.reminders.domain

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.remoteimages.domain.MESSAGE_KEY_TEXT
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.core.storage.TextCodec
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/**
 * A mail or a [draft] that comes back to the top of the Inbox at [at]. It was set at [setAt], in
 * place of an earlier one for the same email. The times are moments, so a new time zone changes the
 * hour they show and not when the mail comes back. [threadId] finds the mail's conversation in a list.
 */
@Serializable
data class Reminder(
    val loginId: String,
    val emailId: String,
    val atMillis: Long,
    val setMillis: Long,
    val threadId: String = "",
    val draft: Boolean = false,
    val reason: ReminderReason = ReminderReason.Asked,
    /** What became of it once its time came; null while it waits. */
    val back: ReminderReturn? = null,
) {
    val mail: MessageKey get() = MessageKey(loginId, emailId)

    val at: Instant get() = Instant.fromEpochMilliseconds(atMillis)

    val setAt: Instant get() = Instant.fromEpochMilliseconds(setMillis)

    val waits: Boolean get() = back == null

    /** When the mail went out, once it came back because nobody replied; else null. */
    val unansweredSince: Instant?
        get() = (reason as? ReminderReason.NoReply)?.sentAt?.takeUnless { waits }
}

/**
 * The mail came back at [atMillis], its row's place in the Inbox. [inInbox] tells whether it was
 * in the inbox then, and [opened] whether the user has opened it since.
 */
@Serializable
data class ReminderReturn(
    val atMillis: Long,
    val inInbox: Boolean,
    val opened: Boolean = false,
) {
    val at: Instant get() = Instant.fromEpochMilliseconds(atMillis)
}

/** Why a mail comes back. [ReminderRules] says what each reason checks, and [returnedLine] what its row says. */
@Serializable
sealed interface ReminderReason {
    /** The user asked for this mail at this time. */
    @Serializable
    @SerialName("asked")
    data object Asked : ReminderReason

    /**
     * Nobody replied to this sent mail, whose Message-ID is [messageId], to any of [recipients]. It
     * went out at [sentAt], or will when the server still holds it. [wait] is what the user chose, so
     * the mail can wait as long again when it is edited or sent at another time. [replaced] is the
     * reminder the user had set on the same mail, which comes back when its send is canceled.
     */
    @Serializable
    @SerialName("noReply")
    data class NoReply(
        val messageId: String?,
        val recipients: List<MailSender>,
        val sentAtMillis: Long,
        val wait: ReplyWait,
        val replaced: Reminder? = null,
    ) : ReminderReason {
        val sentAt: Instant get() = Instant.fromEpochMilliseconds(sentAtMillis)
    }
}

/** The reminders by their mail. The server knows nothing of them, so they are written at once. */
object ReminderStore : StoreSpec<MessageKey, Reminder>(
    "reminders",
    MESSAGE_KEY_TEXT,
    TextCodec.json(Reminder.serializer(), JmapJson),
    commit = true,
)
