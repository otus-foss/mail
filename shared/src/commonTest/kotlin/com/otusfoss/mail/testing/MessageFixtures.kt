package com.otusfoss.mail.testing

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt

val GRACE = MailSender("Grace", "grace@example.org")
val ADA = MailSender("Ada", "ada@example.org")

/** Ada's inbox, mailbox `a` at the server her login reaches. */
val ADA_INBOX = MailLocation("Inbox", "Ada", "ada", mailboxId = "a", mailboxRole = MailboxRole.Inbox)

/**
 * A message from Grace in Ada's inbox. Tests pass every value they read, and `copy` sets the
 * fields this does not take.
 */
internal fun mailMessage(
    id: String,
    sender: MailSender = GRACE,
    subject: String = "",
    body: String = "",
    received: ReceivedAt = ReceivedAt("2026-10-04", "09:30"),
    location: MailLocation = ADA_INBOX,
    emailId: String = "",
): MailMessage = MailMessage(id, sender, subject, body, received, location, emailId = emailId)
