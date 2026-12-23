package com.otusfoss.mail.feature.outofoffice.domain

import kotlinx.datetime.LocalDate

/**
 * One account's automatic reply. Everyone who writes gets [message] from [firstDay] through
 * [lastDay]; without a first day it starts at once, and without a last day it runs until it is
 * turned off.
 */
data class OutOfOfficeReply(
    val enabled: Boolean = false,
    val firstDay: LocalDate? = null,
    val lastDay: LocalDate? = null,
    val message: String = "",
) {
    /** Whether it is on; one whose last day has passed counts as off. */
    fun isOn(today: LocalDate): Boolean = enabled && !hasEnded(today)

    /** Whether replies go out [today]. */
    fun isSending(today: LocalDate): Boolean = isOn(today) && !startsAfter(today)

    fun startsAfter(today: LocalDate): Boolean = firstDay != null && firstDay > today

    /** This reply turned on, without dates once they have passed, or off. */
    fun turned(
        on: Boolean,
        today: LocalDate,
    ): OutOfOfficeReply =
        if (on && hasEnded(today)) {
            copy(enabled = true, firstDay = null, lastDay = null)
        } else {
            copy(enabled = on)
        }

    private fun hasEnded(today: LocalDate): Boolean = lastDay != null && lastDay < today
}
