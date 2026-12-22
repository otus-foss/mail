package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DatedMail
import kotlinx.datetime.LocalDate

/** Whether [dated] can still be acted on: its day is not over on [today], and its mail still has it. */
fun MailDates.stillHas(
    dated: DatedMail,
    today: LocalDate,
): Boolean = dated.date.day >= today && dated.date in this[dated.mail]
