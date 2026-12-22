package com.otusfoss.mail.core.dates.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.dates.presentation.canRemove
import com.otusfoss.mail.core.dates.presentation.key
import com.otusfoss.mail.core.dates.presentation.removeWithUndo
import com.otusfoss.mail.core.dates.presentation.stillHas
import kotlinx.datetime.LocalDate

/**
 * The sheet of [dated], a date of the mail with [subject], wherever it is opened. It looks the date
 * up in the calendar, and what the user chooses is kept in [events], with what came of it in
 * [toasts]. Add to calendar is a row here unless the strip that opened the sheet [addsInStrip]. Once
 * that day is over on [today], or the mail has that date no more, it closes and changes nothing.
 */
@Composable
fun MailDateSheet(
    dated: DatedMail,
    subject: String,
    events: DateEvents,
    today: LocalDate,
    toasts: ToastState,
    onDismiss: () -> Unit,
    addsInStrip: Boolean = false,
) {
    if (!events.dates.stillHas(dated, today)) {
        LaunchedEffect(dated) { onDismiss() }
        return
    }
    var adding by remember(dated) { mutableStateOf(false) }
    LaunchedEffect(dated.key()) { events.watch(dated) }
    val saved = events.isSaved(dated)
    DateSheet(
        dated.date,
        today,
        onChange = { events.change(dated, it, toasts) },
        onRemove = { events.dates.removeWithUndo(dated.mail, toasts) },
        onDismiss = onDismiss,
        onAdd = { adding = true }.takeIf { !saved && !addsInStrip && events.canAdd(dated) },
        onUnsave = { events.remove(dated, toasts) }.takeIf { saved && events.canRemove(dated) },
    )
    if (adding) {
        AddToCalendar(dated, subject, events, today, toasts, onClose = { adding = false }, onDone = onDismiss)
    }
}
