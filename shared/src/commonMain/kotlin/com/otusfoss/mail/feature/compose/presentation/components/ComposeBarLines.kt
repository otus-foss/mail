package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_attach_file
import com.otusfoss.core.designsystem.resources.symbol_error
import com.otusfoss.core.designsystem.resources.symbol_hourglass_empty
import com.otusfoss.core.designsystem.shared.actionbar.components.BarNotice
import com.otusfoss.core.designsystem.shared.actionbar.components.BarSummary
import com.otusfoss.core.designsystem.shared.controls.elements.Announcement
import com.otusfoss.core.designsystem.shared.rows.components.CollapsibleValue
import com.otusfoss.core.designsystem.theme.tokens.overlays.ActionBarTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.feature.compose.presentation.ComposeAttachments
import com.otusfoss.mail.feature.compose.presentation.ComposeState

/**
 * The one line above the bar: the first file that keeps the mail from going out, or else, once a
 * reminder is set, what goes with the mail, which opens the [room]'s panel. Send itself shows the time
 * the mail goes out. While the user types, [shown] is false and there is no line, so a screen reader
 * hears from here which file keeps Send off.
 */
@Composable
internal fun ComposeBarLines(
    state: ComposeState,
    room: ComposeRoom,
    shown: Boolean,
) {
    val stopped = state.draft.attachments.firstOrNull { it.id in state.attachments.failures }
    val summary = LocalDateFormatter.current.planLabel(state.draft.filesLabel, state.reminder.remindAt)
    CollapsibleValue(stopped.takeIf { shown }) { file -> StopNotice(file, state.attachments) }
    if (!shown && stopped != null) {
        val (problem, way) = stopWords(stopped, state.attachments)
        Announcement("$problem. $way")
    }
    CollapsibleValue(summary.takeIf { shown && stopped == null }) { text ->
        val icon =
            if (state.draft.filesLabel == null) Res.drawable.symbol_hourglass_empty else Res.drawable.symbol_attach_file
        BarSummary(icon, text, room::toggle, Modifier.padding(bottom = ActionBarTokens.gap))
    }
}

/** Why [file] keeps the mail from going out, with a way past it: another try, or going without a file too large. */
@Composable
private fun StopNotice(
    file: DraftAttachment,
    attachments: ComposeAttachments,
) {
    val tooLarge = attachments.failures[file.id] == UploadFailure.TooLarge
    val (problem, way) = stopWords(file, attachments)
    BarNotice(
        Res.drawable.symbol_error,
        problem,
        way,
        { if (tooLarge) attachments.remove(file.id) else attachments.retry(file.id) },
        Modifier.padding(bottom = ActionBarTokens.gap),
    )
}

/** What is wrong with [file], and the way past it. */
private fun stopWords(
    file: DraftAttachment,
    attachments: ComposeAttachments,
): Pair<String, String> =
    if (attachments.failures[file.id] == UploadFailure.TooLarge) {
        "${file.shownName} is too large" to "Remove"
    } else {
        "${file.shownName} couldn't upload" to "Retry"
    }
