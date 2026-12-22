package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.presentation.components.MailDateSheet
import com.otusfoss.mail.core.messages.presentation.components.mailToday
import com.otusfoss.mail.feature.inbox.presentation.RowDates

/** The date whose sheet a row's pill opened over the list. It does not outlive the screen. */
internal class DateChoice {
    private var chosen by mutableStateOf<DatedMail?>(null)

    fun open(dated: DatedMail) {
        chosen = dated
    }

    @Composable
    fun Sheet(dates: RowDates) {
        val dated = chosen ?: return
        MailDateSheet(dated, dates.kept, mailToday(), dates.toasts) { chosen = null }
    }
}
