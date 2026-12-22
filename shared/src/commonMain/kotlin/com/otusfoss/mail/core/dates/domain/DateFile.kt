package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** The calendar file of a mail, which only the server can read. */
@Serializable
data class DateFile(
    val blobId: String,
    /** What the file gives; null until the server has answered for it. */
    val found: FoundDates? = null,
)

/** The [MailDate.booking] of an event that a calendar file names by [uid]. */
internal fun fileBooking(uid: String): String = "ics:$uid"

/** Whether only the mail's calendar file gave this date, not its booking data as well. */
internal val MailDate.isFromFileAlone: Boolean
    get() = uid?.let { booking == fileBooking(it) } == true

/**
 * This with what the mail's calendar [file] gives. An event that the booking data names too stays
 * one date, as the data reads it, which takes the file's uid. When the data only calls a booking
 * off, the file adds no date.
 */
internal fun FoundDates.with(file: FoundDates): FoundDates {
    val onlyCalledOff = calledOff.isNotEmpty() && dates.none { it.source == DateSource.Booking }
    val added = if (onlyCalledOff) emptyList() else file.dates
    return copy(
        dates = added.fold(dates) { all, date -> all.naming(date) }.soonestFirst(),
        calledOff = (calledOff + file.calledOff).distinct(),
    )
}

/** These dates with [file]'s: the booked date of the same event takes its uid, else it joins them. */
private fun List<MailDate>.naming(file: MailDate): List<MailDate> {
    val named = indexOfFirst { it.isBookingOf(file) }
    return if (named <
        0
    ) {
        this + file
    } else {
        mapIndexed { at, date -> if (at == named) date.copy(uid = file.uid) else date }
    }
}

/** Whether this is booking data for the event of [file]: at the same moment, or on the same day and clock. */
private fun MailDate.isBookingOf(file: MailDate): Boolean {
    if (kind != DateKind.Event || source != DateSource.Booking || uid != null) return false
    val own = moment
    val other = file.moment
    return if (own != null && other != null) {
        own == other
    } else {
        day == file.day && (time == null || file.time == null || time == file.time)
    }
}

/** When it starts, if the mail says where its clock is. */
private val MailDate.moment: Instant?
    get() {
        val clock = time
        val place = offset
        return if (clock == null || place == null) null else LocalDateTime(day, clock).toInstant(place)
    }
