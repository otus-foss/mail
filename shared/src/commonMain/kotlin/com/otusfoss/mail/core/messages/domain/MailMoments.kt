package com.otusfoss.mail.core.messages.domain

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Instant

// Rows are ordered by the moment: the clock shows one hour twice when it is set back. Supplied
// mail has only the clock time.

/** When the row's own email arrived. */
internal val MailMessage.moment: Instant
    get() = arrived ?: received.instant()

/** When the email arrived. */
internal val ThreadEmail.moment: Instant
    get() = arrived ?: received.instant()

/** The moment of [lastReceived]. */
internal val MailMessage.lastMoment: Instant
    get() = conversation?.last?.moment ?: moment

/** The moment of [listedAt]. */
internal val MailMessage.listedMoment: Instant
    get() = placedBy?.takeUnless { it.dated }?.at?.toInstant(TimeZone.currentSystemDefault()) ?: lastMoment
