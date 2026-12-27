package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.avatar.shownName
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.bareAddress
import com.otusfoss.core.jmap.calendars.participation
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.mail.core.calendars.data.asChoice
import com.otusfoss.mail.core.calendars.data.repeats
import com.otusfoss.mail.core.dates.data.isOurs
import com.otusfoss.mail.core.messages.domain.displayLine
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.feature.read.domain.DayEvent
import com.otusfoss.mail.feature.read.domain.EventClock
import com.otusfoss.mail.feature.read.domain.EventRepeat
import com.otusfoss.mail.feature.read.domain.EventTime
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import com.otusfoss.mail.feature.read.domain.InviteKind
import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** The event the card is about: the date the user is invited to, or the whole event. */
internal val InviteLookup.shown: CalendarEvent get() = file.invitedDate(file.current)

/**
 * The invite this lookup amounts to at [now] in [zone], without the events of its day; null when
 * its time does not read or no calendar can take it.
 */
internal fun InviteLookup.invite(
    now: Instant,
    zone: TimeZone,
): Invite? {
    val current = shown
    val before = file.stored?.takeIf { file.brings }?.let(file::invitedDate)
    val stored = file.stored
    val time = current.time(zone)
    val target = calendar
    if (time == null || target == null) return null
    val kind =
        when {
            file.cancelled -> InviteKind.Cancelled
            current.isOver(now, zone) && !file.current.repeats -> InviteKind.Over
            file.asksForAnswer -> InviteKind.Invitation
            else -> InviteKind.Event
        }
    return Invite(
        kind,
        current.title.displayLine(),
        current.place?.displayLine(),
        time,
        movedFrom = before?.time(zone)?.takeIf { it.start != time.start },
        elsewhere = current.elsewhere(time, zone),
        repeat = current.repeat(),
        organizer = current.organizerName(),
        answer = InviteAnswer.entries.find { it.status.value == file.participation },
        stored = stored != null,
        calendar = target.asChoice(),
        calendars = writable.map { it.asChoice() },
        day = null,
        zone = current.timeZone.takeUnless { time.allDay },
        removable = (stored ?: current).isOurs,
        replyTo =
            current.organizer
                ?.bareAddress()
                ?.takeIf { kind == InviteKind.Invitation && !it.equals(sender, ignoreCase = true) }
                ?.displayLine(),
    )
}

/**
 * The [events] of a day that belong to the user's shown [InviteLookup.calendars], by start, without
 * the invite itself, whole days, drafts, and what was cancelled or declined.
 */
internal fun InviteLookup.dayEvents(
    events: List<CalendarEvent>,
    zone: TimeZone,
): List<DayEvent> {
    val shown = calendars.filter { it.myRights.mayReadItems && it.isSubscribed && it.isVisible }.associateBy { it.id }
    // The invite itself can be under its booking's uid rather than the file's.
    val own = setOfNotNull(file.parsed.uid, file.stored?.uid)
    return events
        .filter { it.uid !in own && !it.allDay && !it.isCancelled && !it.isDraft }
        .filter {
            it.participation(file.identities)?.value?.participationStatus != InviteAnswer.Declined.status.value
        }.mapNotNull { event ->
            val calendar = event.calendarIds.firstNotNullOfOrNull(shown::get)
            val time = event.time(zone)
            if (calendar == null || time == null) return@mapNotNull null
            DayEvent(
                event.title.displayLine(),
                event.place?.displayLine(),
                time,
                calendar.color,
                busy =
                    event.freeBusyStatus != "free",
            )
        }.sortedBy { it.time.start }
}

internal fun CalendarEvent.time(zone: TimeZone): EventTime? = period(zone)?.let { EventTime(it.start, it.end, allDay) }

/**
 * Whether this event ended before [now]. Whole days and a time without a zone are on the clock of
 * [zone]. Any other ends at a moment, which a local end cannot name when that hour comes twice.
 */
private fun CalendarEvent.isOver(
    now: Instant,
    zone: TimeZone,
): Boolean {
    val clock = if (timeZone == null || allDay) zone else TimeZone.UTC
    val end = period(clock)?.end ?: return false
    return end < now.toLocalDateTime(clock)
}

/** The event's own clock when it reads differently from the device's, [time], in [zone]. */
private fun CalendarEvent.elsewhere(
    time: EventTime,
    zone: TimeZone,
): EventClock? {
    val own = timeZone?.takeUnless { allDay || it == zone.id || '/' !in it } ?: return null
    val there =
        try {
            period(TimeZone.of(own))
        } catch (expected: IllegalTimeZoneException) {
            null
        }
    return there
        ?.takeIf { it.start != time.start }
        ?.let { EventClock(own.substringAfterLast('/').replace('_', ' '), it.start.time, it.end.time) }
}

private fun CalendarEvent.repeat(): EventRepeat? =
    when {
        frequency == null -> null
        !everyTime -> EventRepeat.Other
        else -> EventRepeat.entries.find { it.name.equals(frequency, ignoreCase = true) } ?: EventRepeat.Other
    }

private fun CalendarEvent.organizerName(): String? {
    val address = organizer?.removePrefix("mailto:") ?: return null
    val named = participants.values.firstOrNull { it.calendarAddress.equals(organizer, ignoreCase = true) }
    return shownName(named?.name.orEmpty().displayLine(), address)
}
