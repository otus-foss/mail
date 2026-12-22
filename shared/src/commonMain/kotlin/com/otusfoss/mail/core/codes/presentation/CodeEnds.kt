package com.otusfoss.mail.core.codes.presentation

import com.otusfoss.mail.core.codes.domain.CodeEnd
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.domain.arrivalIn
import com.otusfoss.mail.core.codes.domain.codeEnd
import com.otusfoss.mail.core.codes.domain.codeOfferedUntil
import com.otusfoss.mail.core.messages.domain.MailMessage
import kotlinx.datetime.TimeZone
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
    /** When [code] in [message] stops working; null when the mail names no time or its date does not read. */
    fun of(
        message: MailMessage,
        code: SignInCode,
        zone: TimeZone,
    ): CodeEnd? {
        if (!findDates()) return null
        val lifetime = code.lifetime ?: recorded(message) ?: return null
        return message.received.arrivalIn(zone)?.let { codeEnd(it, lifetime) }
    }

    /** Until when a list offers to copy [code]; null while it always does. */
    fun offeredUntil(
        message: MailMessage,
        code: SignInCode,
        zone: TimeZone,
    ): Instant? {
        if (!findDates()) return null
        val arrived = message.received.arrivalIn(zone) ?: return null
        return codeOfferedUntil(arrived, of(message, code, zone))
    }
}
