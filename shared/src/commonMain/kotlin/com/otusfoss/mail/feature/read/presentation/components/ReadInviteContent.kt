package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.core.designsystem.mail.read.components.InviteAnswerOption
import com.otusfoss.core.designsystem.mail.read.components.InviteAnswers
import com.otusfoss.core.designsystem.mail.read.components.InviteCalendarLabel
import com.otusfoss.core.designsystem.mail.read.components.InviteContent
import com.otusfoss.core.designsystem.mail.read.components.InviteFooter
import com.otusfoss.core.designsystem.mail.read.components.InviteLine
import com.otusfoss.core.designsystem.mail.read.components.InviteStep
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.day.components.DayBlock
import com.otusfoss.core.designsystem.shared.day.components.InviteDay
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.mail.core.calendars.presentation.components.tint
import com.otusfoss.mail.feature.read.domain.DayEvent
import com.otusfoss.mail.feature.read.domain.DayFit
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import com.otusfoss.mail.feature.read.domain.InviteKind
import com.otusfoss.mail.feature.read.domain.dayFit
import com.otusfoss.mail.feature.read.presentation.InviteCardState
import com.otusfoss.mail.feature.read.presentation.InviteDates
import com.otusfoss.mail.feature.read.presentation.clock
import com.otusfoss.mail.feature.read.presentation.label
import com.otusfoss.mail.feature.read.presentation.lines
import com.otusfoss.mail.feature.read.presentation.shortLabel
import com.otusfoss.mail.feature.read.presentation.shownTitle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** What the card of this invite says, with its dates read by [dates]. */
internal fun InviteCardState.content(dates: InviteDates): InviteContent {
    val time = dates.label(invite.time)
    return when (invite.kind) {
        InviteKind.Cancelled -> {
            InviteContent(
                invite.organizer?.let { "Cancelled by $it" } ?: "Cancelled",
                detail = null,
                listOf(InviteLine(time, struck = true)),
                calendarLabel().takeIf { invite.stored },
                fit = null,
                footer = removal().takeIf { invite.stored },
            )
        }

        InviteKind.Over -> {
            val lines = listOfNotNull(time, invite.place).map { InviteLine(it) }
            InviteContent(
                "This event is over",
                dates.start(invite.time),
                lines,
                calendar = null,
                fit = null,
                footer = null,
            )
        }

        InviteKind.Invitation, InviteKind.Event -> {
            val lines = invite.lines(dates).map { InviteLine(it) }
            val detail = detail()
            val calendar = calendarLabel(asDetail = detail == null && unsent == null)
            InviteContent(time, detail, lines, calendar, fit(), footer())
        }
    }
}

/**
 * The few words under the time: an overlap, that it moved, or that the time is free. Without any, the
 * calendar it is in or would go to takes their place.
 */
private fun InviteCardState.detail(): String? {
    if (unsent != null) return null
    val events = invite.day?.takeIf { !invite.decided && !invite.time.allDay }
    val fit = events?.let { dayFit(invite.time, it) }
    return when {
        fit is DayFit.Overlaps -> fit.shortLabel
        invite.movedFrom != null && !invite.decided -> "Moved"
        events != null -> "Free"
        invite.kind == InviteKind.Event && invite.stored -> "Added"
        else -> null
    }
}

private fun InviteCardState.footer(): InviteFooter? =
    when {
        unsent != null -> InviteStep(UiAction("Try again", onClick = ::retry), note = "Your answer wasn't sent")
        invite.kind == InviteKind.Invitation -> InviteAnswers(InviteAnswer.entries.map { answerOption(it) })
        invite.stored -> removal().takeIf { mayRemove }
        else -> InviteStep(UiAction("Add", onClick = ::add))
    }

private fun InviteCardState.answerOption(answer: InviteAnswer): InviteAnswerOption {
    val chosen = invite.answer == answer
    return InviteAnswerOption(answer.label(chosen), chosen) { answer(answer) }
}

private fun InviteCardState.removal() = InviteStep(UiAction("Remove", onClick = ::remove))

/** The calendar, which opens the picker only when the event could go to another. */
private fun InviteCardState.calendarLabel(asDetail: Boolean = false): InviteCalendarLabel {
    val pick = { picking = true }.takeIf { invite.calendars.any { it != invite.calendar } }
    return InviteCalendarLabel(invite.calendar.name, invite.calendar.tint, pick, asDetail)
}

/** How it fits into the day, which matters only until the user decided. */
private fun InviteCardState.fit(): String? =
    invite.day
        ?.takeIf { !invite.decided }
        ?.let { dayFit(invite.time, it) }
        ?.label

/** The day the invite unfolds into; null when it has none to show or nothing is left to decide. */
internal fun Invite.dayView(dates: InviteDates): InviteDay? {
    val events = day?.takeIf { kind == InviteKind.Invitation || kind == InviteKind.Event } ?: return null
    val date = time.start.date
    val own = DayEvent(title, place, time, calendar.color)
    return InviteDay(
        own.block(date, dates, proposed = !decided || answer == InviteAnswer.Declined),
        // A meeting past midnight is checked against the next day too, which this one day cannot show.
        events.filter { it.time.start.date <= date }.map { it.block(date, dates) },
    ) { hour -> clockTime(LocalTime(hour, minute = 0)) }
}

/** Whether the user settled it. A declined invite is decided too, but keeps its outline in the day. */
private val Invite.decided: Boolean
    get() = if (kind == InviteKind.Invitation) answer != null else stored

/** This event within [date], cut at its midnights. */
private fun DayEvent.block(
    date: LocalDate,
    dates: InviteDates,
    proposed: Boolean = false,
): DayBlock {
    val start = if (time.start.date < date) 0 else time.start.time.minutes
    val end = if (time.end.date > date) DAY_MINUTES else time.end.time.minutes
    // The block shows one day, so what a screen reader hears names both days of a longer event.
    val said = if (time.start.date == time.end.date) time.clock() else dates.label(time)
    return DayBlock(shownTitle, place, said, start, end, FolderColor.nearest(color), proposed)
}

private val LocalTime.minutes: Int get() = toSecondOfDay() / SECONDS_IN_MINUTE

private const val SECONDS_IN_MINUTE = 60
private const val DAY_MINUTES = 24 * 60
