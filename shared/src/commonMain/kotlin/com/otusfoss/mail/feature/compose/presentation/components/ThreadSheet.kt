package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.formatNamedDay
import com.otusfoss.core.designsystem.mail.read.components.ThreadEntry
import com.otusfoss.core.designsystem.mail.read.components.ThreadMessageRow
import com.otusfoss.core.designsystem.mail.read.components.ThreadStrip
import com.otusfoss.core.designsystem.shared.controls.components.SegmentedToggle
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.shared.rows.elements.Caption
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.feature.compose.domain.QuoteMode
import com.otusfoss.mail.feature.compose.domain.ThreadMessage
import com.otusfoss.mail.feature.compose.presentation.ReplyThread

/** The earlier messages of a reply's thread above its bar; tapping it runs [onOpen]. */
@Composable
internal fun ReplyThreadStrip(
    thread: ReplyThread,
    onOpen: () -> Unit,
) {
    val dates = LocalDateFormatter.current
    val entries = thread.messages.map { it.entry(dates) }
    val latest = thread.messages.first()
    ThreadStrip(
        entries,
        summary = "${entries.size} earlier messages",
        detail = "Latest: ${latest.sender.shownName}, ${dates.formatNamedDay(latest.date)}",
        onOpen = onOpen,
    )
}

/** Every earlier message of the thread, and how much of it the reply quotes. */
@Composable
internal fun ThreadSheet(
    thread: ReplyThread,
    onDismiss: () -> Unit,
) {
    SheetFrame("Earlier in this thread", onDismiss) {
        val dates = LocalDateFormatter.current
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            thread.messages.forEach { message ->
                ThreadMessageRow(message.entry(dates), Modifier.heightIn(min = SheetTokens.previewRowHeight))
            }
        }
        Column(
            Modifier.sheetBodyInset().padding(top = SheetTokens.gap),
            verticalArrangement = Arrangement.spacedBy(SheetTokens.rowPadding),
        ) {
            Caption("Quote in your reply")
            SegmentedToggle(
                QuoteMode.entries.map { it.label },
                QuoteMode.entries.indexOf(thread.quoteMode),
                { thread.quote(QuoteMode.entries[it]) },
            )
        }
    }
}

private fun ThreadMessage.entry(dates: DateFormatter): ThreadEntry =
    ThreadEntry(sender.shownName, sender.chipAvatar, dates.formatNamedDay(date), preview)

private val QuoteMode.label: String
    get() =
        when (this) {
            QuoteMode.Thread -> "Whole thread"
            QuoteMode.Latest -> "Latest only"
            QuoteMode.None -> "None"
        }
