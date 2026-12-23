package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.otusfoss.core.designsystem.mail.read.components.ContextLine
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime

/** Says why [reminders] brought [page] back: nobody replied. It closes when a reply ends the reminder. */
@Composable
internal fun NoReplyLine(
    page: MailMessage,
    reminders: Reminders,
    today: LocalDate,
) {
    LaunchedEffect(reminders) { reminders.load() }
    val all by reminders.all.collectAsState()
    val since = all?.get(MessageKey(page.location.accountId, page.emailId))?.unansweredSince
    LineSlot(since) {
        val sent = it.toLocalDateTime(TimeZone.currentSystemDefault()).date
        ContextLine(Res.drawable.symbol_notifications, "No reply yet", detail = sentAgo(sent, today))
    }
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

private const val DAYS_IN_WEEK = 7
