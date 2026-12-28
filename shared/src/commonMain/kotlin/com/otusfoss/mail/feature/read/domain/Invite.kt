package com.otusfoss.mail.feature.read.domain

import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/**
 * The calendar [file] that came with [message]. [bookings] are the mail's dates that booking data
 * names too, whose event an earlier mail of the booking may have added.
 */
data class InviteFile(
    val message: MailMessage,
    val file: MailAttachment,
    val bookings: List<CalendarDate> = emptyList(),
)

/**
 * The events that mail brings, and the user's calendars they go to. Each change looks the event up
 * again first, so an event the server or another device added meanwhile is changed, not doubled.
 * A change returns false when it was not saved.
 */
interface Invites {
    /**
     * What [source] asks for; null when it holds no single event for the user, the login has no
     * calendar to write to, or the server is out of reach. Looking never changes a calendar.
     */
    suspend fun find(source: InviteFile): Invite?

    /**
     * Puts the event in the calendar [calendarId]; without one, as when the user picked none, it
     * stays where it is, or goes to the default calendar. With an [answer] the server also sends it
     * to the organizer; without one, as for an event file, it sends nothing. Nothing is saved when
     * the event is no longer at the time of [seen], the invite as the user saw it.
     */
    suspend fun save(
        source: InviteFile,
        calendarId: String?,
        answer: InviteAnswer?,
        seen: Invite? = null,
    ): Boolean

    /** Moves the event, already in a calendar, to [calendarId]. Its answer stays, and nobody hears of it. */
    suspend fun move(
        source: InviteFile,
        calendarId: String,
    ): Boolean

    /**
     * Takes the event out of the user's calendar and tells nobody. An event with others in it, or
     * that repeats, stays unless it was called off, and so does one that [seen] showed as called
     * off and no longer is.
     */
    suspend fun remove(
        source: InviteFile,
        seen: Invite? = null,
    ): Boolean
}

/** What a calendar file asks of the user. */
enum class InviteKind {
    /** Its organizer waits for an answer. */
    Invitation,

    /** An event to keep, with nobody to answer. */
    Event,

    /** Its organizer called it off. */
    Cancelled,

    /** It has ended and does not repeat. */
    Over,
}

/** The answers iTIP has for an invitation. */
enum class InviteAnswer { Accepted, Maybe, Declined }

/** How often an event repeats. */
enum class EventRepeat { Daily, Weekly, Monthly, Yearly, Other }

/** An event from a calendar file as the device's user sees it, with the day it falls on. */
data class Invite(
    val kind: InviteKind,
    val title: String,
    val place: String?,
    val time: EventTime,
    /** When it was, in the user's calendar, before this mail moved it. */
    val movedFrom: EventTime?,
    /** Its own time zone's clock, when that differs from the device's. */
    val elsewhere: EventClock?,
    val repeat: EventRepeat?,
    /** The organizer's name or address; null when nobody organizes it. */
    val organizer: String?,
    /** The user's answer; null while the organizer waits for one. */
    val answer: InviteAnswer?,
    /** Whether it is in the user's calendar already. */
    val stored: Boolean,
    /** The calendar it is in, or goes to. */
    val calendar: CalendarChoice,
    /** Every calendar it could go to. */
    val calendars: List<CalendarChoice>,
    /** The other events of its day, by start; null for a whole day, or when they could not be read. */
    val day: List<DayEvent>?,
    /** The time zone the event is in; null for a whole day, or a time that names none. */
    val zone: String? = null,
    /** Whether nobody else is in it and it does not repeat, so its card may take it out. */
    val removable: Boolean = true,
    /** The organizer's address, which an answer goes to, when the mail came from somebody else. */
    val replyTo: String? = null,
)

/** From [start] to [end] on the device's clock. An [allDay] event ends at the midnight after its last day. */
data class EventTime(
    val start: LocalDateTime,
    val end: LocalDateTime,
    val allDay: Boolean = false,
)

/** The clock at the event's own [city], such as "New York". */
data class EventClock(
    val city: String,
    val start: LocalTime,
    val end: LocalTime,
)

/** Another event of the user, in a calendar of [color]. It keeps them [busy] unless marked free. */
data class DayEvent(
    val title: String,
    val place: String?,
    val time: EventTime,
    val color: String?,
    val busy: Boolean = true,
)
