package com.otusfoss.mail.feature.read.domain

import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.original
import com.otusfoss.mail.core.messages.domain.withContent

/**
 * A forward of [page] with the [content] of its body. A body that could not load leaves the page's
 * preview, so the forward is marked as cut short and carries no files.
 */
fun forwardOf(
    page: MailMessage,
    content: MessageContent?,
): ComposeRequest.Forward =
    if (content == null) {
        ComposeRequest.Forward(page.original().copy(bodyTruncated = true))
    } else {
        ComposeRequest.Forward(page.withContent(content).original(), content.forwardFiles)
    }
