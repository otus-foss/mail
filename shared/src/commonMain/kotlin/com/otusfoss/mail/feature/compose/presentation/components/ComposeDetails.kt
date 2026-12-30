package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.otusfoss.core.designsystem.mail.read.components.MailDetailLine
import com.otusfoss.core.designsystem.mail.read.components.MailPeople
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.panels.components.GrownPanelLayers
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.RecipientField
import com.otusfoss.mail.feature.compose.presentation.recipients

/**
 * The compose page's grown panel: who the mail is from, everyone it goes to by name, its files, and
 * when it goes out and comes back. A row shows only once it has something to say. A person leads back
 * to their line, the files to where they are in the mail, and the times [open] their sheets.
 */
@Composable
internal fun ComposeDetails(
    state: ComposeState,
    recentFrom: List<String>,
    room: ComposeRoom,
    open: (ComposeSheet) -> Unit,
) {
    val density = LocalDensity.current
    GrownPanelLayers(
        room.expansion,
        lastStopOpen = false,
        quick = {},
        lastStop = {},
        shared = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { room.heights.rows = with(density) { it.height.toDp() } }
                    .sheetInset(),
            ) {
                if (state.draft.from != null) MailDetailLine("From") { FromPill(state, recentFrom) }
                RecipientField.entries.forEach { PeopleOf(state, it, room.expansion::collapse) }
                PlanRows(state, room, open)
            }
        },
    )
}

/** The people in [field] by name, if it has any. A tap on one brings the panel back and opens their line. */
@Composable
private fun PeopleOf(
    state: ComposeState,
    field: RecipientField,
    onLeave: () -> Unit,
) {
    val people = state.draft.recipients(field).map { it.recipient() }
    if (people.isEmpty()) return
    MailPeople(
        field.name,
        people,
        onPerson = {
            onLeave()
            state.focus.next = field
        },
    )
}

/** What goes with the mail and what happens to it: its files, its send time, and its reminder. */
@Composable
private fun PlanRows(
    state: ComposeState,
    room: ComposeRoom,
    open: (ComposeSheet) -> Unit,
) {
    val dates = LocalDateFormatter.current
    state.draft.filesLabel?.let { files ->
        MailDetailLine("Files") { ValueButton(files, "$files. Show in the mail", room::showFiles) }
    }
    state.sendAt?.let(dates::sendTimeLabel)?.let { time ->
        MailDetailLine("Send later") {
            ValueButton(time, "Send later, $time. Change", { open(ComposeSheet.SendLater) })
        }
    }
    state.reminder.remindAt?.let(dates::noReplyLabel)?.let { day ->
        MailDetailLine("Reminder") {
            ValueButton(day, "Reminder, $day. Change", { open(ComposeSheet.ReplyWait) })
        }
    }
}
