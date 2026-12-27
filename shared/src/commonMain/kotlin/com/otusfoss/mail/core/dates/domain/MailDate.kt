package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toInstant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Duration

/** What a date in a mail is for. */
@Serializable
enum class DateKind {
    /** Something to pay, or to hand in, by that day. */
    Due,

    /** The day a subscription goes on and costs again. */
    Renewal,

    /** The day a free trial ends. */
    TrialEnd,

    /** The day of a ticket, a booking, or an appointment. */
    Event,
    ;

    /** Whether there is something to do by that day. An event is somewhere to be instead. */
    val isDeadline: Boolean get() = this != Event
}

/**
 * A date that matters in a mail: its [day], with the [time] an event starts, both as the mail prints
 * them. [offset] is the place's time zone when the mail names one, and [minutes] how long the event
 * lasts. [title] names a booking, and [booking] is its number with the part of the trip it is for,
 * which tells a later mail about the same booking. [source] says where the date was read.
 */
@Serializable
data class MailDate(
    val kind: DateKind,
    val day: LocalDate,
    val time: LocalTime? = null,
    val offset: UtcOffset? = null,
    val minutes: Int? = null,
    val title: String? = null,
    val booking: String? = null,
    val source: DateSource,
    /** The day the mail itself names, once the user chose another. It tells the date from the mail's others. */
    val found: LocalDate? = null,
    /** The time the mail itself names, once the user chose another. It tells two sessions on one day apart. */
    val foundTime: LocalTime? = null,
    /** The uid the mail's calendar file gives the event, which its calendar event takes. */
    val uid: String? = null,
    /** The month a bill is for, when its mail names one, which need not be the month it is due in. */
    val billed: Int? = null,
    /** The bookings of the other seats or passengers this date stands for, besides [booking]. */
    val alsoBooked: List<String> = emptyList(),
)

/** The number of [MailDate.booking], without the part of the trip it is for. */
internal val MailDate.bookingNumber: String? get() = booking?.substringBefore('|')

/** The day the mail names, which is not [MailDate.day] once the user chose another. */
internal val MailDate.namedDay: LocalDate get() = found ?: day

/** Whether the user gave this date another day or time than the mail names. */
internal val MailDate.isSetByUser: Boolean get() = found != null || foundTime != null

/** The time the mail names, which is not [MailDate.time] once the user chose another. */
internal val MailDate.namedTime: LocalTime? get() = foundTime ?: time

/**
 * This date on [day] at [time], as the user chose them on a device in [zone]. [MailDate.found] and
 * [MailDate.foundTime] hold the day and the time the mail names while these are others.
 */
fun MailDate.movedTo(
    day: LocalDate,
    time: LocalTime?,
    zone: TimeZone,
): MailDate =
    copy(
        day = day,
        time = time,
        offset = offsetOn(day, time, zone),
        found = namedDay.takeIf { it != day },
        foundTime = namedTime.takeIf { it != time },
    )

/**
 * The offset this date keeps on [day] at [time]. One that [zone] did not have at the old clock names
 * another place, which stays. The device's own names no place, so on another day the time counts as
 * local, also over a clock change. It counts as local too when a clock change on the same day gives
 * the new time another offset.
 */
private fun MailDate.offsetOn(
    day: LocalDate,
    time: LocalTime?,
    zone: TimeZone,
): UtcOffset? {
    val local = zone.has(offset, this.day, this.time)
    val stays = !local || (day == this.day && zone.has(offset, day, time))
    return offset.takeIf { stays }
}

/**
 * Whether this zone is at [offset] at the moment [time] on [day] names with it. A clock turned back
 * passes an hour twice, so one local time can have two offsets.
 */
private fun TimeZone.has(
    offset: UtcOffset?,
    day: LocalDate,
    time: LocalTime?,
): Boolean = offset != null && time != null && offsetAt(LocalDateTime(day, time).toInstant(offset)) == offset

/**
 * Whether [other] is this date of its mail, whatever day and time the user gave one of them. A time
 * that only one of them names tells nothing, since a later reading can add it.
 */
internal fun MailDate.isSameDateAs(other: MailDate): Boolean =
    kind == other.kind && booking == other.booking && title == other.title && isNamedWith(other)

/** Whether the mail names both for one day and time, as far as it gives both a time. */
internal fun MailDate.isNamedWith(other: MailDate): Boolean {
    val times = listOfNotNull(namedTime, other.namedTime)
    return namedDay == other.namedDay && times.distinct().size < 2
}

/** By day, then time, a day without a time first. */
internal fun List<MailDate>.soonestFirst(): List<MailDate> =
    sortedWith(
        compareBy<MailDate> {
            it.day
        }.thenBy { it.time },
    )

/** Where a date was read, which the date sheet tells the user. */
@Serializable
sealed interface DateSource {
    /** The mail's own words, such as "Zahlbar bis 29. Januar 2027", with the date from [start] until [end]. */
    @Serializable
    @SerialName("words")
    data class Words(
        val text: String,
        val start: Int,
        val end: Int,
    ) : DateSource

    /** Data the sender added for apps: a booking in the mail's markup, or a calendar file. */
    @Serializable
    @SerialName("booking")
    data object Booking : DateSource
}

/**
 * What the finder read in one mail: its [dates], soonest first, the bookings it [calledOff], how
 * long its one-time code works from its arrival, when the mail says, and what its words take back
 * from the conversation's older mail.
 */
@Serializable
data class FoundDates(
    val dates: List<MailDate> = emptyList(),
    val calledOff: List<CalledOff> = emptyList(),
    val codeLifetime: Duration? = null,
    val withdrawals: List<Withdrawal> = emptyList(),
)

/**
 * A [MailDate.booking] that a mail calls off, and the [day] it was for when the mail says so, since two
 * parts of one trip can share a booking.
 */
@Serializable
data class CalledOff(
    val booking: String,
    val day: LocalDate? = null,
)
