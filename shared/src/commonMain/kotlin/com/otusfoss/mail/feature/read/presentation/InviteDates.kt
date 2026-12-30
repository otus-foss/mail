package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.core.dateformat.formatNamedDay
import com.otusfoss.mail.core.messages.presentation.weekdayLabel
import com.otusfoss.mail.feature.read.domain.DayEvent
import com.otusfoss.mail.feature.read.domain.DayFit
import com.otusfoss.mail.feature.read.domain.EventRepeat
import com.otusfoss.mail.feature.read.domain.EventTime
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus

/** How dates in an invite read: with the user's [format], and the year only when it is not that of [today]. */
internal class InviteDates(
    private val format: DateFormatter,
    private val today: LocalDate,
) {
    /** "Wed 14 Oct, 14:00 to 15:30", or both days when it runs past midnight. */
    fun label(time: EventTime): String {
        val from = time.start.date
        // A whole day ends at the next midnight, which is not part of it.
        val last = if (time.allDay) time.end.date.minus(1, DateTimeUnit.DAY) else time.end.date
        return when {
            time.allDay && last <= from -> day(from)
            time.allDay -> "${day(from)} to ${day(last)}"
            time.start == time.end -> moment(time.start)
            last == from -> "${moment(time.start)} to ${clockTime(time.end.time)}"
            else -> "${moment(time.start)} to ${moment(time.end)}"
        }
    }

    /** Where it moved from: its old start is enough to recognize it. */
    fun start(time: EventTime): String = if (time.allDay) day(time.start.date) else moment(time.start)

    /** The start as short as a word can say it: "6 Jan, 14:00" and "6 Jan", or the day alone for a whole day. */
    fun short(time: EventTime): List<String> {
        val date = time.start.date
        val day = format.formatNamedDay(date, withYear = date.year != today.year)
        return listOfNotNull("$day, ${clockTime(time.start.time)}".takeUnless { time.allDay }, day)
    }

    private fun moment(at: LocalDateTime) = "${day(at.date)}, ${clockTime(at.time)}"

    private fun day(date: LocalDate) = format.weekdayLabel(date, today)
}

/** "12:30 to 13:30". */
internal fun EventTime.clock(): String = "${clockTime(start.time)} to ${clockTime(end.time)}"

/** The lines under the time of an invite that still stands: what changed, where, and how often. */
internal fun Invite.lines(dates: InviteDates): List<String> =
    listOfNotNull(
        movedFrom?.let { "Moved from ${dates.start(it)}" },
        elsewhere?.let { "${clockTime(it.start)} to ${clockTime(it.end)} in ${it.city}" },
        place,
        repeat?.label,
    )

private val EventRepeat.label: String
    get() =
        when (this) {
            EventRepeat.Daily -> "Repeats daily"
            EventRepeat.Weekly -> "Repeats weekly"
            EventRepeat.Monthly -> "Repeats monthly"
            EventRepeat.Yearly -> "Repeats yearly"
            EventRepeat.Other -> "Repeats"
        }

internal val DayFit.label: String
    get() =
        when (this) {
            is DayFit.Overlaps -> "Overlaps ${event.shownTitle}, ${event.time.clock()}"
            is DayFit.After -> "Free, ${gap(minutes)} after ${event.shownTitle}"
            is DayFit.Before -> "Free, ${gap(minutes)} before ${event.shownTitle}"
        }

/** The same without the times, for the invite's line. */
internal val DayFit.Overlaps.shortLabel: String get() = "Overlaps ${event.shownTitle}"

internal val DayEvent.shownTitle: String
    get() = title.ifBlank { "Untitled event" }

private fun gap(minutes: Long): String {
    val hours = minutes / MINUTES_IN_HOUR
    val rest = minutes % MINUTES_IN_HOUR
    return when {
        minutes == 0L -> "right"
        hours == 0L -> "$rest min"
        rest == 0L -> "$hours h"
        else -> "$hours h $rest min"
    }
}

/** What the button for this answer says, before and after it is [chosen]. */
internal fun InviteAnswer.label(chosen: Boolean): String =
    when (this) {
        InviteAnswer.Accepted -> if (chosen) "Accepted" else "Accept"
        InviteAnswer.Maybe -> "Maybe"
        InviteAnswer.Declined -> if (chosen) "Declined" else "Decline"
    }

private const val MINUTES_IN_HOUR = 60
