package com.otusfoss.mail.feature.outofoffice.domain

import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant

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
    /**
     * The moments the server starts and stops at, which can fall within [firstDay] and [lastDay], as
     * after another app or time zone set them; null for days picked since the reply was read.
     */
    val startsAt: Instant? = null,
    val endsAt: Instant? = null,
) {
    /** Whether it is on; one whose end has passed counts as off. */
    fun isOn(
        today: LocalDate,
        now: Instant = Clock.System.now(),
    ): Boolean = enabled && !hasEnded(today, now)

    /** Whether replies go out [today]. */
    fun isSending(
        today: LocalDate,
        now: Instant = Clock.System.now(),
    ): Boolean = isOn(today, now) && !startsAfter(today, now)

    fun startsAfter(
        today: LocalDate,
        now: Instant = Clock.System.now(),
    ): Boolean = (firstDay != null && firstDay > today) || (startsAt != null && startsAt > now)

    /** This reply with these days; a day that stays keeps its moment. */
    fun withDays(
        first: LocalDate?,
        last: LocalDate?,
    ): OutOfOfficeReply =
        copy(
            firstDay = first,
            lastDay = last,
            startsAt = startsAt.takeIf { first == firstDay },
            endsAt = endsAt.takeIf { last == lastDay },
        )

    /** This reply turned on, without dates once they have passed, or off. */
    fun turned(
        on: Boolean,
        today: LocalDate,
        now: Instant = Clock.System.now(),
    ): OutOfOfficeReply =
        if (on && hasEnded(today, now)) {
            withDays(first = null, last = null).copy(enabled = true)
        } else {
            copy(enabled = on)
        }

    private fun hasEnded(
        today: LocalDate,
        now: Instant,
    ): Boolean = (lastDay != null && lastDay < today) || (endsAt != null && endsAt <= now)
}
