package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.settings.domain.PhraseHighlights
import com.otusfoss.mail.feature.read.domain.HIGHLIGHT_TEXT_LIMIT

/** Account and message ids distinguish requests but never reach the worker. */
internal data class HighlightRequest(
    private val account: String,
    private val message: String,
    private val email: String,
    private val revision: String,
    private val hideQuote: Boolean,
    val minimumWords: Int,
    val densityPercent: Int,
) {
    companion object {
        fun forPage(
            message: MailMessage,
            content: MessageContent?,
            choice: PhraseHighlights,
            preview: Boolean,
            hideQuote: Boolean,
        ): HighlightRequest? {
            val minimum = choice.length.minimumWords ?: return null
            if (preview || content == null || content.html?.truncated == true || content.truncated ||
                content.signInCode != null
            ) {
                return null
            }
            val html = content.html
            val source = html?.html ?: content.text
            val limit = if (html == null) HIGHLIGHT_TEXT_LIMIT else HTML_LIMIT
            if (source.length > limit || source.isBlank()) return null
            val account = message.location.accountId
            return HighlightRequest(
                account,
                message.id,
                message.emailId,
                source,
                hideQuote,
                minimum,
                choice.amount.densityPercent,
            )
        }
    }
}

private const val HTML_LIMIT = 256 * 1024
