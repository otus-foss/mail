package com.otusfoss.mail.core.dates.domain

import kotlinx.serialization.Serializable

/** What the finder read in one mail. */
@Serializable
data class DateRecord(
    /** The finder that read it, [DATE_FINDER_VERSION]. */
    val version: Int,
    /** When the mail arrived, in epoch milliseconds. */
    val arrived: Long,
    /** The registrable domain of a sender the user's server verified; null for any other sender. */
    val sender: String? = null,
    val found: FoundDates = FoundDates(),
) {
    /** Whether the mail gave anything: a date, a booking it calls off, or how long its code works. */
    val hasFindings: Boolean get() = found != FoundDates()
}
