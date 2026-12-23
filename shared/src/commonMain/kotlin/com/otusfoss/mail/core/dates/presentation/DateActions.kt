package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate

/** Whether [dated] can still be acted on: its day is not over on [today], and its mail still has it. */
fun MailDates.stillHas(
    dated: DatedMail,
    today: LocalDate,
): Boolean = dated.date.day >= today && dated.date in this[dated.mail]

/**
 * Takes every date off [mail] and says so in [toasts], where Undo puts them back as they were. A
 * mail with none left says nothing.
 */
fun MailDates.removeWithUndo(
    mail: MessageKey,
    toasts: ToastState,
) {
    if (this[mail].isEmpty()) return
    val undo = remove(mail)
    // What could not be saved is still there.
    if (this[mail].isNotEmpty()) return
    toasts.show(ToastMessage("Date removed", UiAction("Undo", onClick = undo)))
}
