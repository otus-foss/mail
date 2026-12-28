package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalMessage

/** The people the original went to, whose address a reply or forward is sent from. */
internal fun ComposeRequest.addressedTo(): List<MailSender> =
    when (this) {
        is ComposeRequest.New -> emptyList()
        is ComposeRequest.Reply -> original.addressedTo()
        is ComposeRequest.FollowUp -> listOf(original.from)
        is ComposeRequest.Forward -> original.addressedTo()
        is ComposeRequest.Resume -> from.addressedTo()
    }

/** Without a SimpleLogin alias: SimpleLogin refuses a reply sent from it, and takes one from the mailbox. */
private fun OriginalMessage.addressedTo(): List<MailSender> =
    (to + cc).filterNot { EmailAddressKey(it.address) == EmailAddressKey(delivery.alias) }

/** The addresses the server delivered the answered or forwarded mail to. */
internal fun ComposeRequest.deliveredTo(): List<String> =
    when (this) {
        is ComposeRequest.New, is ComposeRequest.FollowUp -> emptyList()
        is ComposeRequest.Reply -> original.delivery.delivered
        is ComposeRequest.Forward -> original.delivery.delivered
        is ComposeRequest.Resume -> from.deliveredTo()
    }
