package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.presentation.components.MailDateSheet
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.components.mailToday
import com.otusfoss.mail.feature.inbox.presentation.RowDates

/** The date whose sheet a row's pill opened over the list. It does not outlive the screen. */
internal class DateChoice {
    private var chosen by mutableStateOf<RowDate?>(null)

    fun open(
        row: MailMessage,
        dated: DatedMail,
    ) {
        chosen = RowDate(dated, row.subject)
    }

    @Composable
    fun Sheet(dates: RowDates) {
        val (dated, subject) = chosen ?: return
        MailDateSheet(dated, subject, dates.events, mailToday(), dates.toasts, onDismiss = { chosen = null })
    }
}

/** A date of a row with the row's subject, which names the event when the mail's data has no title. */
private data class RowDate(
    val dated: DatedMail,
    val subject: String,
)
