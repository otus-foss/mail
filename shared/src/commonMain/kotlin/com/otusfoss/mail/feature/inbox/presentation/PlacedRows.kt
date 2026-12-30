package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.inbox.components.RowLine
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.mail.core.dates.presentation.pillWords
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.listedAt
import com.otusfoss.mail.core.messages.domain.toLocalDateTime
import com.otusfoss.mail.core.messages.presentation.components.presetTimeLabel
import com.otusfoss.mail.core.messages.presentation.listDateLabel
import com.otusfoss.mail.core.settings.domain.ListOrder
import com.otusfoss.mail.core.settings.domain.MailListLayout
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime

/**
 * When the mail came; for a row that waits, when it comes back or goes out, such as "Mon Oct 19, 8:00";
 * and for a row that is there for its date, the words of that date, such as "Due tomorrow".
 */
internal fun MailMessage.dateLabel(
    layout: MailListLayout,
    dates: DateFormatter,
    today: LocalDate,
): String {
    val ahead = placedBy?.takeIf { it.upcoming && !it.dated }
    val waitsUntil = ahead?.at ?: goesOut(today)
    return ahead?.shows?.let { dates.pillWords(it, today) }
        ?: waitsUntil?.let { dates.presetTimeLabel(it, today.atTime(0, 0)) }
        ?: dates.listDateLabel(listedAt, today, layout)
}

/**
 * When a scheduled mail goes out, which Mail also gives the server as its arrival. Null for a day before
 * [today]: another app's scheduled mail arrives when it is written.
 */
private fun MailMessage.goesOut(today: LocalDate): LocalDateTime? =
    received
        .takeIf { location.mailboxRole == MailboxRole.Scheduled }
        ?.toLocalDateTime()
        ?.takeIf { it.date >= today }

/** Whether the row names its date in place of when the mail came. */
internal val MailMessage.showsDate: Boolean get() = placedBy?.shows != null

/** This line behind [reason], why the mail came back, when there is one. */
private fun RowLine.after(reason: String?): RowLine {
    if (reason == null) return this
    return RowLine("$reason · $text", icon = Res.drawable.symbol_notifications)
}

/** Who did not reply, which stands in place of the row's people until the mail is opened; null for any other row. */
internal val MailMessage.awaitedLine: RowLine?
    get() = returnedLine?.takeIf { awaited != null }?.let { RowLine(it, icon = Res.drawable.symbol_notifications) }

/** The second line, behind why the mail came back unless [people] already says it. */
internal fun MailMessage.secondLine(
    layout: MailListLayout,
    subject: RowLine,
    people: RowLine,
    preview: String,
): RowLine =
    when {
        !layout.showSender -> RowLine(preview)
        layout.order == ListOrder.SenderFirst -> subject
        else -> people
    }.after(returnedLine.takeIf { awaitedLine == null || !layout.showSender })
