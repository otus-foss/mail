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
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.sendsTooLate

/**
 * The one line above the bar: what keeps Send off, which is an address that could not load, or else a time
 * the account can't hold, or else a file, or else, once a reminder is set, what goes with the mail, which
 * opens the [room]'s panel. Send itself shows the time the mail goes out. While the user types, [shown] is
 * false and there is no line, so a screen reader hears from here why Send stays off. [onSchedule] opens
 * the Send later sheet.
 */
@Composable
internal fun ComposeBarLines(
    state: ComposeState,
    room: ComposeRoom,
    shown: Boolean,
    onSchedule: () -> Unit,
) {
    val stop = addressStop(state) ?: timeStop(state, onSchedule) ?: fileStop(state)
    val summary = LocalDateFormatter.current.planLabel(state.draft.filesLabel, state.reminder.remindAt)
    CollapsibleValue(stop.takeIf { shown }) { StopNotice(it) }
    if (!shown && stop != null) Announcement("${stop.problem}. ${stop.way}")
    CollapsibleValue(summary.takeIf { shown && stop == null }) { text ->
        val icon =
            if (state.draft.filesLabel == null) Res.drawable.symbol_hourglass_empty else Res.drawable.symbol_attach_file
        BarSummary(icon, text, room::toggle, Modifier.padding(bottom = ActionBarTokens.gap))
    }
}

/** What keeps the mail from going out and the [way] past it; a sentence [wraps] rather than fades. */
private class Stop(
    val problem: String,
    val way: String,
    val wraps: Boolean = true,
    val act: () -> Unit,
)

private fun addressStop(state: ComposeState): Stop? =
    Stop("Couldn't load your addresses", "Retry") { state.loadIdentities(again = true) }
        .takeIf { state.addressesMissing }

/** A time further ahead than From's account holds mail, to change where that account can schedule. */
private fun timeStop(
    state: ComposeState,
    onSchedule: () -> Unit,
): Stop? {
    if (!state.sendsTooLate) return null
    val problem = "This account can't send that late"
    return if (state.maxDelaySeconds > 0) {
        Stop(problem, "Change time", act = onSchedule)
    } else {
        Stop(problem, "Remove time") { state.sendAt = null }
    }
}

/** The first file that keeps the mail from going out: another try, or going without a file too large. */
private fun fileStop(state: ComposeState): Stop? {
    val attachments = state.attachments
    val file = state.draft.attachments.firstOrNull { it.id in attachments.failures } ?: return null
    return if (attachments.failures[file.id] == UploadFailure.TooLarge) {
        Stop("${file.shownName} is too large", "Remove", wraps = false) { attachments.remove(file.id) }
    } else {
        Stop("${file.shownName} couldn't upload", "Retry", wraps = false) { attachments.retry(file.id) }
    }
}

@Composable
private fun StopNotice(stop: Stop) {
    BarNotice(
        Res.drawable.symbol_error,
        stop.problem,
        stop.way,
        stop.act,
        Modifier.padding(bottom = ActionBarTokens.gap),
        stop.wraps,
    )
}
