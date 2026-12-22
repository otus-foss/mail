package com.otusfoss.mail.core.codes.presentation

import com.otusfoss.mail.core.codes.domain.CodeEnd
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.domain.codeEnd
import com.otusfoss.mail.core.codes.domain.codeOfferedUntil
import com.otusfoss.mail.core.messages.domain.MailMessage
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * When the one-time codes in mail end, as every screen reads it: the arrival plus the lifetime the
 * text at hand names, else the one the record of the mail holds ([recorded]), since a list knows
 * only the preview. While [findDates] is false, as without one, no code ends. Both are read while
 * drawing, so what they answer changes with them.
 */
class CodeEnds(
    private val findDates: () -> Boolean = { false },
    private val recorded: (MailMessage) -> Duration? = { null },
) {
    /** When [code] in [message] stops working; null when the mail names no time or no arrival. */
    fun of(
        message: MailMessage,
        code: SignInCode,
    ): CodeEnd? {
        val lifetime = if (findDates()) code.lifetime ?: recorded(message) else null
        return lifetime?.let { length -> message.arrived?.let { codeEnd(it, length) } }
    }

    /** Until when a list offers to copy [code]; null while it always does. */
    fun offeredUntil(
        message: MailMessage,
        code: SignInCode,
    ): Instant? = message.arrived?.takeIf { findDates() }?.let { codeOfferedUntil(it, of(message, code)) }
}
