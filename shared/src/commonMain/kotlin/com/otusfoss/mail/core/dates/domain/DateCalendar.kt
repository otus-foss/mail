package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalTime

/** A mail's date, as the calendar is asked about it. */
data class CalendarDate(
    val mail: MessageKey,
    /** With the uid of a calendar file that only another mail about its booking has. */
    val date: MailDate,
    /** The registrable domain of the mail's verified sender, which a booking number belongs to. */
    val sender: String? = null,
    /** The uid of the event this device saved from this mail, which then names it. */
    val uid: String? = null,
    /** Whether the mail holds another date of the same booking, as for a trip there and back. */
    val sharesBooking: Boolean = false,
    /** The time the mail names, when the day alone would name two of its dates, as two sessions. */
    val session: LocalTime? = null,
    /** The time zone of the event this device saved, which the date's own times are of. */
    val zone: String? = null,
    /**
     * Whether this device added the event of the date's file uid, from any mail. Without that, an
     * event under that uid is somebody else's entry, such as the file as the user imported it.
     */
    val written: Boolean = false,
    /**
     * The server's ids of the events this device added under that uid, so that one the user imported
     * after deleting the added one is told apart; empty when not all of them are known.
     */
    val writtenAs: Set<String> = emptySet(),
)

/**
 * What adding a date came to: its event's [uid], not [written] where somebody else's holds the date,
 * and the server's [eventId] of the event written.
 */
data class EventSave(
    val uid: String,
    val written: Boolean = true,
    val eventId: String? = null,
)

/** What goes into the calendar: what the user saw, in the calendar they chose. */
data class CalendarEntry(
    val title: String,
    val span: DateSpan,
    val calendarId: String,
)

/** What a login's calendars say about one date. */
sealed interface DateLookup {
    /** The login has no calendars. */
    data object NoCalendars : DateLookup

    /** It has calendars, and none can be written to. */
    data object ReadOnly : DateLookup

    /** The calendars could not be read, as when the server is out of reach. */
    data object Unreachable : DateLookup

    /**
     * Events can be saved into one of [calendars], and into [chosen] when the user picks none: the
     * one the event is in, else the default. [uid] names the date's event, which is [event] now,
     * in [zone] when it has a time there. It is not [ours] to move or remove once others are in it
     * or it repeats, nor under a file's uid when this device did not add it.
     */
    data class Writable(
        val calendars: List<CalendarChoice>,
        val chosen: CalendarChoice,
        val uid: String,
        val event: EventState,
        val zone: String? = null,
        val ours: Boolean = true,
    ) : DateLookup
}

/** Whether the date's event is in the calendar. */
enum class EventState {
    Missing,

    /** It starts when the date does. */
    AtDate,

    /** It starts at another time, since the user or a later mail moved one of the two. */
    Elsewhere,
}

/** How moving an event with its date went. */
enum class EventMove {
    Moved,

    /** The user put it somewhere else, or it is not the app's to change, and it stays as it is. */
    Left,

    /** There is none to move. */
    Gone,

    /** It could not be moved. */
    Failed,
}

/** How taking a date's event out of the calendar went. */
enum class EventRemoval {
    /** It is gone, also one that was gone already. */
    Removed,

    /** It is not the app's to remove: a meeting, a series, or somebody else's entry. */
    Kept,

    /** It could not be removed. */
    Failed,
}

/**
 * The events of dates in the calendar of the mail's login. A date has one event, the same on every
 * device and at every try. Each change looks the event up again first.
 */
interface DateCalendar {
    suspend fun find(date: CalendarDate): DateLookup

    /**
     * Saves [entry] as the event of [date], moving the event that is there instead of adding a
     * second one. Null when it was not saved.
     */
    suspend fun save(
        date: CalendarDate,
        entry: CalendarEntry,
    ): EventSave?

    /** Moves the event of [date] to where the date is now, when it still starts where [from] did. */
    suspend fun move(
        date: CalendarDate,
        from: MailDate,
    ): EventMove

    /** Takes the event of [date] out of the calendar, when it is still the app's to remove. */
    suspend fun remove(date: CalendarDate): EventRemoval
}
