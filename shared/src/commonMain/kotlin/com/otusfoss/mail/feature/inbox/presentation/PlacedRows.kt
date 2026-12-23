package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.inbox.components.RowLine
import com.otusfoss.core.designsystem.mail.inbox.components.RowTextPart
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.listedAt
import com.otusfoss.mail.core.messages.presentation.components.presetTimeLabel
import com.otusfoss.mail.core.messages.presentation.listDateLabel
import com.otusfoss.mail.core.settings.domain.ListOrder
import com.otusfoss.mail.core.settings.domain.MailListLayout
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime

/** When the mail came, or when a row that waits comes back, such as "Mon Oct 19, 8:00". */
internal fun MailMessage.dateLabel(
    layout: MailListLayout,
    dates: DateFormatter,
    today: LocalDate,
): String =
    placedBy
        ?.takeIf { it.upcoming }
        ?.let { dates.presetTimeLabel(it.at, today.atTime(0, 0)) }
        ?: dates.listDateLabel(listedAt, today, layout)

/** This line behind [reason], why the mail came back, when there is one. */
private fun RowLine.after(reason: String?): RowLine {
    if (reason == null) return this
    val lead = listOf(RowTextPart(reason), RowTextPart(" · ", quiet = true))
    return RowLine(lead + parts, icon = Res.drawable.symbol_notifications)
}

/** Who did not reply, which stands in place of the row's people until the mail is opened; null for any other row. */
internal val MailMessage.awaitedLine: RowLine?
    get() = returnedLine?.takeIf { awaited != null }?.let { RowLine(listOf(RowTextPart(it))) }

/** The second line, behind why the mail came back unless [people] already says it. */
internal fun MailMessage.secondLine(
    layout: MailListLayout,
    subject: RowLine,
    people: RowLine,
    preview: String,
): RowLine =
    when {
        !layout.showSender -> RowLine(listOf(RowTextPart(preview)))
        layout.order == ListOrder.SenderFirst -> subject
        else -> people
    }.after(returnedLine.takeIf { awaitedLine == null || !layout.showSender })
