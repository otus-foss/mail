package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.core.designsystem.shared.feedback.components.InfoStrip
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime

/**
 * The strip of [page] once [reminders] brought it back because nobody replied. It folds away when a
 * reply ends the reminder while the page is open.
 */
@Composable
internal fun NoReplyStrip(
    page: MailMessage,
    reminders: Reminders,
    today: LocalDate,
) {
    LaunchedEffect(reminders) { reminders.load() }
    val all by reminders.all.collectAsState()
    val since = all?.get(MessageKey(page.location.accountId, page.emailId))?.unansweredSince
    var sent by remember(page.id) { mutableStateOf(since) }
    if (since != null) sent = since
    Collapsible(expanded = since != null) {
        sent?.let { ReadNoReplyStrip(it.toLocalDateTime(TimeZone.currentSystemDefault()).date, today) }
    }
}

/** Says why a mail came back: nobody replied since it was [sent], counted to [today]. */
@Composable
fun ReadNoReplyStrip(
    sent: LocalDate,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    InfoStrip(Res.drawable.symbol_notifications, "No reply yet", sentAgo(sent, today), null, modifier)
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
