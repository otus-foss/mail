package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.otusfoss.core.designsystem.mail.read.components.MailItem
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** When [page] was sent, while a reminder brought it back because nobody replied; else null. */
@Composable
internal fun noReply(
    lines: PageLines,
    page: MailMessage,
): PageFact.NoReply? {
    val reminders = lines.act.reminders ?: return null
    LaunchedEffect(reminders) { reminders.load() }
    val all by reminders.all.collectAsState()
    val since = all?.get(MessageKey(page.location.accountId, page.emailId))?.unansweredSince
    return since?.let(PageFact::NoReply)
}

/** Says why a mail came back. It closes when a reply ends the reminder. */
@Composable
internal fun NoReplyItem(
    sent: Instant,
    today: LocalDate,
) {
    val date = sent.toLocalDateTime(TimeZone.currentSystemDefault()).date
    MailItem(Res.drawable.symbol_notifications, NO_REPLY, detail = sentAgo(date, today))
}

/** How long ago a mail was [sent], such as "Sent a week ago" or "Sent 3 days ago". */
internal fun sentAgo(
    sent: LocalDate,
    today: LocalDate,
): String =
    when (val days = sent.daysUntil(today)) {
        0 -> "Sent today"
        1 -> "Sent yesterday"
        DAYS_IN_WEEK -> "Sent a week ago"
        2 * DAYS_IN_WEEK -> "Sent two weeks ago"
        else -> "Sent $days days ago"
    }

internal const val NO_REPLY = "No reply yet"

private const val DAYS_IN_WEEK = 7
