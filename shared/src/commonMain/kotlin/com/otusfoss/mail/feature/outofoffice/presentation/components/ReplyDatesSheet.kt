package com.otusfoss.mail.feature.outofoffice.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.dates.components.DateRangePicker
import com.otusfoss.core.designsystem.shared.dates.components.RangeDays
import com.otusfoss.core.designsystem.shared.overlays.components.ListSheet
import com.otusfoss.mail.core.messages.presentation.components.mailToday
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeReply
import kotlinx.datetime.LocalDate

/**
 * Picks the days [reply] covers, from today on. Done hands [onDone] the first and last day, the
 * same one when only one is tapped, or nulls after Clear, for a reply that runs until turned off.
 */
@Composable
internal fun ReplyDatesSheet(
    reply: OutOfOfficeReply,
    dates: DateFormatter,
    onDone: (firstDay: LocalDate?, lastDay: LocalDate?) -> Unit,
    onDismiss: () -> Unit,
) {
    var start by rememberSaveable { mutableStateOf(reply.firstDay?.toString()) }
    var end by rememberSaveable { mutableStateOf(reply.lastDay?.toString()) }
    // Done without a tap leaves the saved days, which may have an open end.
    var changed by rememberSaveable { mutableStateOf(false) }
    ListSheet(
        "Dates",
        onDismiss,
        done =
            UiAction("Done", onClick = {
                if (changed) onDone(start?.let(LocalDate::parse), (end ?: start)?.let(LocalDate::parse))
                onDismiss()
            }),
        onClear = {
            start = null
            end = null
            changed = true
        },
        scrolls = true,
    ) {
        DateRangePicker(start, end, dates, RangeDays.FromToday, mailToday()) { first, last ->
            start = first
            end = last
            changed = true
        }
    }
}
