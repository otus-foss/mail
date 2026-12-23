package com.otusfoss.mail.core.reminders.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailSender
import kotlin.time.Instant

/** What a reminder's notification and row need to know of its mail when the time comes. */
data class RemindedMail(
    /** Who sent it; null for a draft without a sender. */
    val sender: MailSender?,
    val subject: String,
    val preview: String,
    /** The To and Cc addresses and those it was delivered to, for previews chosen per address. */
    val recipients: List<String>,
    val inInbox: Boolean,
    /** The roles of its account's mailboxes, which decide its notification's buttons. */
    val mailboxRoles: Set<MailboxRole> = emptySet(),
    /** Whether its account can send, as far as the device can tell now. */
    val canSend: Boolean = false,
    /** Its conversation, which mail sent from here only has once the server filed it; empty when unknown. */
    val threadId: String = "",
    /** When it arrived, which the end of its code counts from; null for a draft only the device has. */
    val arrived: Instant? = null,
    /** Whether a mailing list sent it, whose mail never gives a code. */
    val fromList: Boolean = false,
    /** Whether [recipients] may lack the delivery addresses, which the device's copy of a list does not keep. */
    val recipientsPartial: Boolean = false,
)

sealed interface MailLookup {
    data class Found(
        val mail: RemindedMail,
    ) : MailLookup

    /** Deleted, in Trash or Spam only, or for a draft, sent or discarded. */
    data object Gone : MailLookup

    /** The server did not answer and the device does not hold the mail. */
    data object Unknown : MailLookup
}

/** Finds the mail a reminder is about, on the server or else on the device. */
fun interface RemindedMails {
    suspend fun find(reminder: Reminder): MailLookup
}
