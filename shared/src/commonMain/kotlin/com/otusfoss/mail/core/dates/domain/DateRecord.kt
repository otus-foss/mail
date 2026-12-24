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
    /**
     * Which [DateJudge] said what the mail's days are for, whose dates are then all of [found]'s;
     * [UNJUDGED] when none has yet, and null when the finder left it nothing to judge.
     */
    val judge: Int? = null,
) {
    /** Whether the mail gave anything: a date, a booking it calls off, or how long its code works. */
    val hasFindings: Boolean get() = found != FoundDates()

    /** Whether [found]'s dates are what a [DateJudge] took the mail's days for. */
    val isJudged: Boolean get() = judge != null && judge != UNJUDGED

    /** Whether the server is still to be asked about the mail's calendar file. */
    val awaitsFile: Boolean get() = file != null && file.found == null

    /** Whether this finder, and the judge of version [judge] when there is one, have read the mail. */
    fun isReadBy(judge: Int?): Boolean =
        version == DATE_FINDER_VERSION && (judge == null || this.judge == null || this.judge == judge)

    /** This record as the finder alone left it. */
    fun withoutJudge(): DateRecord =
        if (isJudged) copy(found = found.copy(dates = emptyList()), judge = UNJUDGED) else this

    /** This record once the server read its file as [read]. Only for one that [awaitsFile]. */
    fun withFile(read: FoundDates): DateRecord = copy(found = found.with(read), file = file?.copy(found = read))
}

/** Stands for the judge of a mail with days that none has judged yet. */
const val UNJUDGED = 0
