package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.otusfoss.core.dateformat.currentLocalDate
import com.otusfoss.core.designsystem.mail.inbox.components.CompactRowText
import com.otusfoss.core.designsystem.mail.inbox.components.RowMark
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.presentation.pillWords
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.feature.inbox.presentation.RowDates

/** The date a row's pill names, in its words. */
internal data class RowDatePill(
    val dated: DatedMail,
    val words: String,
)

/**
 * [message]'s date pill, worked out while drawing. The day is read inside, so a new date, a
 * correction, or midnight recomposes only the rows whose pill they change.
 */
@Composable
internal fun rememberRowDatePill(
    message: MailMessage,
    dates: RowDates?,
): RowDatePill? {
    val formatter = LocalDateFormatter.current
    val pinned = LocalToday.current
    val clock = LocalMailClock.current
    val pill by remember(message, dates, formatter, pinned, clock) {
        derivedStateOf {
            val today = pinned ?: clock?.today ?: currentLocalDate()
            dates?.of(message, today)?.let { RowDatePill(it, formatter.pillWords(it.date, today)) }
        }
    }
    return pill
}

/**
 * This row with [pill] in place of its folders, which [onClick] opens. Its marks stay, except an
 * invitation's beside an event's pill: both draw the same calendar.
 */
internal fun CompactRowText.withDate(
    pill: RowDatePill,
    onClick: () -> Unit,
): CompactRowText {
    val event = pill.dated.date.kind == DateKind.Event
    return copy(
        quickUse = UiAction(pill.words, Res.drawable.symbol_event.takeIf { event }, onClick = onClick),
        quickUseDescription = SHOW_DATE,
        marks = if (event) marks - RowMark.Invite else marks,
        description = "$description ${if (event) "Event ${pill.words}" else pill.words}.",
    )
}

private const val SHOW_DATE = "Show the date"
