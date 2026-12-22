package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.UtcOffset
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
    /** The uid the mail's calendar file gives the event, which its calendar event takes. */
    val uid: String? = null,
)

/** The number of [MailDate.booking], without the part of the trip it is for. */
internal val MailDate.bookingNumber: String? get() = booking?.substringBefore('|')

/** The day the mail names, which is not [MailDate.day] once the user chose another. */
internal val MailDate.namedDay: LocalDate get() = found ?: day

/**
 * This date on [day] at [time], as the user chose them. A new time drops [MailDate.offset], since it
 * is a clock time of the user's own, and [MailDate.found] holds the day the mail names while [day]
 * is another one.
 */
fun MailDate.movedTo(
    day: LocalDate,
    time: LocalTime?,
): MailDate =
    copy(
        day = day,
        time = time,
        offset = offset.takeIf { time == this.time },
        found = (found ?: this.day).takeIf { it != day },
    )

/** Whether [other] is this date of its mail, whatever day and time the user gave one of them. */
internal fun MailDate.isSameDateAs(other: MailDate): Boolean =
    kind == other.kind &&
        booking == other.booking &&
        title == other.title &&
        (found ?: day) == (other.found ?: other.day)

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
