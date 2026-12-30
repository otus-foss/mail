package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.currentLocalDate
import com.otusfoss.core.designsystem.mail.inbox.components.CompactRowText
import com.otusfoss.core.designsystem.mail.inbox.components.RowEnd
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.presentation.SHORT_TOMORROW
import com.otusfoss.mail.core.dates.presentation.SHOW_DATE
import com.otusfoss.mail.core.dates.presentation.pillWords
import com.otusfoss.mail.core.dates.presentation.ticketWords
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.isDated
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.feature.inbox.presentation.ConversationRowModel
import com.otusfoss.mail.feature.inbox.presentation.RowDates
import kotlinx.datetime.LocalDate

/** The date a row's pill names, in its words. */
internal data class RowDatePill(
    val dated: DatedMail,
    val words: String,
    /** The pill says when a row on top of the Inbox takes place, so the row leaves out when its mail came. */
    val replacesArrival: Boolean = false,
) {
    /** [words] as screen readers say them, with no short forms. */
    val spoken: String get() = words.replace(SHORT_TOMORROW, "Tomorrow")
}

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
            dates?.of(message, today)?.let { formatter.rowDatePill(it, message.isDated, today) }
        }
    }
    return pill
}

/** The pill for [dated]. A row [onTop] of the Inbox says when its event is, not only on which day. */
internal fun DateFormatter.rowDatePill(
    dated: DatedMail,
    onTop: Boolean,
    today: LocalDate,
): RowDatePill {
    val ticket = if (onTop) ticketWords(dated.date, today) else null
    return RowDatePill(dated, ticket ?: pillWords(dated.date, today), replacesArrival = ticket != null)
}

/** The row's text with [pill], without the arrival time where the pill says when the row's event is. */
internal fun ConversationRowModel.withPill(
    pill: RowDatePill,
    onClick: () -> Unit,
): CompactRowText = (ticketText.takeIf { pill.replacesArrival } ?: text).withDate(pill, onClick)

/** This row with [pill] in place of its mark or folder, which [onClick] opens. */
internal fun CompactRowText.withDate(
    pill: RowDatePill,
    onClick: () -> Unit,
): CompactRowText {
    val event = pill.dated.date.kind == DateKind.Event
    return copy(
        end =
            RowEnd.QuickUse(
                UiAction(pill.words, Res.drawable.symbol_event.takeIf { event }, onClick = onClick),
                SHOW_DATE,
            ),
        description = "$description ${if (event) "Event ${pill.spoken}" else pill.spoken}.",
    )
}
