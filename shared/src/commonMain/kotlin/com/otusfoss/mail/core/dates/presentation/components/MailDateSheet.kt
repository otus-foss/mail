package com.otusfoss.mail.core.dates.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.dates.presentation.removeWithUndo
import com.otusfoss.mail.core.dates.presentation.stillHas
import kotlinx.datetime.LocalDate

/**
 * The sheet of [dated], one of the [dates] as of [today], wherever it is opened. What the user
 * chooses is kept there, with Undo in [toasts]. Once that day is over, or the mail has that date no
 * more, it closes and changes nothing.
 */
@Composable
fun MailDateSheet(
    dated: DatedMail,
    dates: MailDates,
    today: LocalDate,
    toasts: ToastState,
    onDismiss: () -> Unit,
) {
    if (dates.stillHas(dated, today)) {
        DateSheet(
            dated.date,
            today,
            onChange = { dates.change(dated.mail, dated.date, it) },
            onRemove = { dates.removeWithUndo(dated.mail, toasts) },
            onDismiss = onDismiss,
        )
    } else {
        LaunchedEffect(dated) { onDismiss() }
    }
}
