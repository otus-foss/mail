package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.inbox.components.RowLine
import com.otusfoss.core.designsystem.mail.inbox.components.RowTextPart
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.mail.core.dates.presentation.pillWords
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.listedAt
import com.otusfoss.mail.core.messages.presentation.components.presetTimeLabel
import com.otusfoss.mail.core.messages.presentation.listDateLabel
import com.otusfoss.mail.core.settings.domain.MailListLayout
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime

/**
 * When the mail came; for a row that waits, when it comes back, such as "Mon Oct 19, 8:00"; and for a
 * row that is there for its date, the words of that date, such as "Due tomorrow".
 */
internal fun MailMessage.dateLabel(
    layout: MailListLayout,
    dates: DateFormatter,
    today: LocalDate,
): String {
    val ahead = placedBy?.takeIf { it.upcoming && !it.dated } ?: return dates.listDateLabel(listedAt, today, layout)
    return ahead.shows?.let { dates.pillWords(it, today) } ?: dates.presetTimeLabel(ahead.at, today.atTime(0, 0))
}

/** Whether the row names its date in place of when the mail came. */
internal val MailMessage.showsDate: Boolean get() = placedBy?.shows != null

/** This line behind [reason], why the mail came back, when there is one. */
internal fun RowLine.after(reason: String?): RowLine {
    if (reason == null) return this
    val lead = listOf(RowTextPart(reason), RowTextPart(" · ", quiet = true))
    return RowLine(lead + parts, icon = Res.drawable.symbol_notifications)
}
