package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.time.Instant

/** How far apart a file and booking data may put the start of one event. */
private const val NEAR_MINUTES = 15
private const val SECONDS_PER_MINUTE = 60L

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
 * one date, as the data reads it, which takes the file's uid. A file that calls that event off
 * contradicts the data, so the mail gives nothing for it. The file adds no date that the mail's own
 * words cancel or leave open, and none where the data only calls a booking off.
 */
internal fun FoundDates.with(file: FoundDates): FoundDates {
    // A date of a booking the file calls off is there to find it in the booking data, not to be shown.
    val (off, standing) = file.dates.partition { date -> file.calledOff.any { it.booking == date.booking } }
    val contradicted = off.filter { event -> dates.any { it.isBookingOf(event) } }
    val onlyCalledOff = calledOff.isNotEmpty() && dates.none { it.source == DateSource.Booking }
    val added =
        standing.filterNot { date -> onlyCalledOff || withdrawals.any { it.takesFromFile(date) } }
    val named = dates.filterNot { date -> contradicted.any { date.isBookingOf(it) } }
    return copy(
        dates = added.fold(named) { all, date -> all.naming(date) }.soonestFirst(),
        calledOff =
            (
                calledOff +
                    file.calledOff.filterNot { off ->
                        contradicted.any { it.booking == off.booking }
                    }
            ).distinct(),
    )
}

/** These dates with [file]'s: the booked date closest to the same event takes its uid, else it joins them. */
private fun List<MailDate>.naming(file: MailDate): List<MailDate> {
    val named = indices.filter { this[it].isBookingOf(file) }.minByOrNull { this[it].minutesTo(file) ?: 0 }
    if (named == null) return this + file
    return mapIndexed { at, date -> if (at == named) date.copy(uid = file.uid) else date }
}

/**
 * Whether this is booking data for the event of [file]. Two starts at one time are. Starts up to
 * [NEAR_MINUTES] apart on one day are when the titles agree or the booking has none. Where only one
 * of the two has a time, the day says too little, so the titles must agree.
 */
private fun MailDate.isBookingOf(file: MailDate): Boolean {
    if (kind != DateKind.Event || source != DateSource.Booking || uid != null) return false
    val apart = minutesTo(file)
    return when {
        time == null || file.time == null -> day == file.day && (time == file.time || isTitledAs(file))
        apart == null -> false
        else -> apart == 0L || (day == file.day && apart <= NEAR_MINUTES && (title == null || isTitledAs(file)))
    }
}

/** The minutes between two starts: their moments where both say their clock, else the clocks on one day. */
private fun MailDate.minutesTo(file: MailDate): Long? {
    val own = moment
    val other = file.moment
    val clock = time
    val filed = file.time
    return when {
        own != null && other != null -> (other - own).absoluteValue.inWholeMinutes
        clock == null || filed == null || day != file.day -> null
        else -> abs(filed.toSecondOfDay() - clock.toSecondOfDay()) / SECONDS_PER_MINUTE
    }
}

private fun MailDate.isTitledAs(other: MailDate): Boolean = title != null && title.folded() == other.title?.folded()

/** When it starts, if the mail says where its clock is. */
private val MailDate.moment: Instant?
    get() {
        val clock = time
        val place = offset
        return if (clock == null || place == null) null else LocalDateTime(day, clock).toInstant(place)
    }
