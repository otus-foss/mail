package com.otusfoss.mail.feature.compose.presentation.components

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.mail.core.messages.presentation.components.datedDay
import kotlinx.datetime.LocalDateTime

/** When a scheduled message goes, with its date, as the notice and toast say: "Scheduled for Mon Oct 19, 8:00". */
internal fun DateFormatter.scheduledLabel(at: LocalDateTime): String =
    "Scheduled for ${datedDay(at.date)}, ${clockTime(at.time)}"

/** The toast after scheduling for [at]: an edit that kept its time, [before], says only that. */
internal fun DateFormatter.scheduledToast(
    at: LocalDateTime,
    before: LocalDateTime?,
): String = if (at == before) "Edited scheduled mail" else scheduledLabel(at)
