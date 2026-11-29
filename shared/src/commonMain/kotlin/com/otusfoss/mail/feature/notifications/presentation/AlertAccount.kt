package com.otusfoss.mail.feature.notifications.presentation

import com.otusfoss.mail.core.mailbox.MailboxRole

/** What one account lets an alert's buttons do: the roles of its mailboxes, and whether it can send mail. */
data class AlertAccount(
    val mailboxRoles: Set<MailboxRole>,
    val canSend: Boolean,
)
