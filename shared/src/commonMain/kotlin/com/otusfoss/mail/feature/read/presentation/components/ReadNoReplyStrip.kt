package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.core.designsystem.shared.feedback.components.InfoStrip
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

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
