package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.presentation.daysAway
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.presentation.actions.ActionSubject
import com.otusfoss.mail.core.messages.presentation.actions.OfferedAction
import com.otusfoss.mail.core.messages.presentation.actions.offer
import com.otusfoss.mail.core.messages.presentation.comingDayLabel
import com.otusfoss.mail.feature.read.presentation.ReadServices
import com.otusfoss.mail.feature.read.presentation.ReadSheet
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * What a date's line says besides its title, [detail], and the one button it has, [step]. They are
 * decided together, so that the two never speak of different things.
 */
internal class DateFace(
    val detail: String,
    val step: UiAction?,
)

/**
 * The conversation's reminder as a deadline's line uses it: the menu's [offer] of Remind me, null
 * where the menu has none, and the time the conversation [waits] for, null while it waits for none.
 */
internal class DateReminder(
    val offer: OfferedAction?,
    val waits: LocalDateTime?,
)

/** The reminder of the conversation that the actions of [subject], the Read view's menu, work on. */
@Composable
internal fun ReadParts.dateReminder(subject: ActionSubject): DateReminder =
    DateReminder(subject.offer(MailAction.RemindMe), actions?.reminders?.waiting?.of(subject.reminded.single()))

/**
 * The line of a [shown] date. A deadline with a waiting reminder says when it brings the mail back,
 * and its button changes that. Any other date says that it is in the calendar, else how far away it
 * is. An event has Open ticket or Add to calendar, while a deadline has Remind me and keeps Add to
 * calendar in its sheet.
 */
internal fun PageLines.dateFace(
    shown: PageFact.Date,
    format: DateFormatter,
): DateFace {
    val date = shown.dated.date
    val waits = reminder.waits.takeIf { date.kind.isDeadline }
    val detail =
        when {
            waits != null -> "Reminds you ${format.comingDayLabel(waits.date, shown.today)}, ${clockTime(waits.time)}"
            act.services.events.isSaved(shown.dated) -> "In your calendar"
            else -> daysAway(date.day, shown.today)
        }
    return DateFace(detail, if (date.kind.isDeadline) reminder.button(waits) else eventStep(shown))
}

/** Whether the line of [dated] has the Add to calendar button, so that its sheet needs no row for it. */
internal fun ReadState.addsFromLine(
    services: ReadServices,
    dated: DatedMail,
    today: LocalDate,
): Boolean =
    ticket(services, dated, today) == null &&
        !dated.date.kind.isDeadline &&
        !services.events.isSaved(dated) &&
        services.events.canAdd(dated)

/** Remind me, or Change once a time waits; both open the menu's sheet. */
private fun DateReminder.button(waits: LocalDateTime?): UiAction? =
    offer?.let { UiAction(if (waits == null) it.label else "Change", onClick = it.run) }

/**
 * Open ticket once there is one, which opens its file as a tap on the page's files does, else Add to
 * calendar for an event that can still be added.
 */
private fun PageLines.eventStep(shown: PageFact.Date): UiAction? {
    val services = act.services
    return when (val ticket = state.ticket(services, shown.dated, shown.today)) {
        is Ticket.Found -> {
            UiAction("Open ticket") { act.files(ticket.message, listOf(ticket.file)).onOpen(0) }
        }

        Ticket.Awaited -> {
            null
        }

        null -> {
            UiAction("Add to calendar") { state.sheet = ReadSheet.AddDate(shown.dated) }
                .takeIf { state.addsFromLine(services, shown.dated, shown.today) }
        }
    }
}
