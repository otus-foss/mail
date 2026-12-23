package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.read.components.ContextLine
import com.otusfoss.core.designsystem.mail.read.components.ThreadEntry
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_forum
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.ShownFolders
import com.otusfoss.mail.core.messages.domain.folderHint
import com.otusfoss.mail.core.messages.domain.isOwn
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.core.messages.presentation.shortLabel
import com.otusfoss.mail.core.messages.presentation.threadNumber
import com.otusfoss.mail.feature.read.presentation.GrownReadLine
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.LocalDate

/** Where the page at [index] sits in its conversation, over the list of messages a tap grows from it. */
@Composable
internal fun HistoryLine(
    lines: PageLines,
    index: Int,
) {
    val grow = rememberGrow(lines.state, GrownReadLine.Kind.History)
    HistoryTitle(lines, index, open = false, grow.modifier, grow.open)
}

/** The history line itself, on the page and, while [open], at the top of the grown list. */
@Composable
internal fun HistoryTitle(
    lines: PageLines,
    index: Int,
    open: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val row = lines.source.row
    val count = lines.state.messageCount(row)
    val everyFolder =
        lines.state
            .mailboxes(row)
            .values
            .flatten()
            .toSet()
    ContextLine(
        Res.drawable.symbol_forum,
        "${threadNumber(index, count)} of $count messages",
        modifier,
        detail =
            historyDetail(
                folderHint(everyFolder, lines.source.folders, lines.source.cameFrom),
                newest = index == 0,
            ),
        open = open,
        onClickLabel = if (open) "Hide the messages" else "Show the messages",
        onClick = onClick,
    )
}

/** The conversation's other folders, which matter wherever the user is in it; else "Latest" on the [newest] page. */
internal fun historyDetail(
    folders: ShownFolders,
    newest: Boolean,
): String? {
    val names = folders.folders.map { it.name }
    val start = if (folders.also) "also in" else "in"
    return when (names.size) {
        0 -> "Latest".takeIf { newest }
        1 -> "$start ${names.single()}"
        else -> "$start ${names.size} folders"
    }
}

/** One message of the grown list: "You" for the user's own, else the sender, with its date and preview. */
internal fun threadEntry(
    page: MailMessage,
    own: OwnAddresses,
    today: LocalDate,
    dates: DateFormatter,
): ThreadEntry {
    val name = if (page.isOwn(own, page.sender)) "You" else page.sender.shownName
    return ThreadEntry(
        name,
        page.sender.chipAvatar,
        dates.shortLabel(page.received, today),
        page.preview.ifBlank { page.body },
    )
}

/** Opens a line over the page from where it is: put [modifier] on the line and run [open] on a tap. */
internal class LineGrow(
    val modifier: Modifier,
    val open: () -> Unit,
)

@Composable
internal fun rememberGrow(
    state: ReadState,
    kind: GrownReadLine.Kind,
): LineGrow {
    var top by remember { mutableFloatStateOf(0f) }
    return LineGrow(Modifier.onGloballyPositioned { top = it.positionInRoot().y }) {
        state.grown = GrownReadLine(kind, top)
    }
}
