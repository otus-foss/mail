package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.testing.mailMessage

/** Grace's message e1 as the inbox lists it, with only its short preview for a body. */
internal val OPENED_MESSAGE =
    mailMessage(
        "ada/e1",
        subject = "Plans",
        body = "Short preview",
        location = MailLocation("Inbox", "Ada", "ada", mailboxRole = MailboxRole.Inbox),
        emailId = "e1",
    ).copy(preview = "Short preview")
