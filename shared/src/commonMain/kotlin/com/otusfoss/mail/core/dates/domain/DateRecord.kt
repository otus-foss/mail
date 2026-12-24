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
    /** The mail's calendar file, from a verified sender; what it gives is in [found] too. */
    val file: DateFile? = null,
) {
    /** Whether the mail gave anything: a date, a booking it calls off, or how long its code works. */
    val hasFindings: Boolean get() = found != FoundDates()

    /** Whether the server is still to be asked about the mail's calendar file. */
    val awaitsFile: Boolean get() = file != null && file.found == null

    /** This record once the server read its file as [read]. Only for one that [awaitsFile]. */
    fun withFile(read: FoundDates): DateRecord = copy(found = found.with(read), file = file?.copy(found = read))
}
