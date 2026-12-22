package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.components.MoveChoice
import com.otusfoss.mail.core.messages.presentation.components.rememberMoveChoice
import com.otusfoss.mail.feature.inbox.presentation.OpenRequest

/**
 * The open message, the selected rows, the row whose [preview] is open, [previewed], and the row
 * gestures that change them; [selectAll] selects the rows given. [moveChoice] is the Move to sheet
 * a row's Move swipe or its preview opens.
 */
internal class InboxRows(
    val opened: MailMessage?,
    val selected: List<MailMessage>,
    val previewed: MailMessage?,
    val gestures: RowGestures,
    val moveChoice: MoveChoice,
    val selectAll: (List<MailMessage>) -> Unit,
    val close: () -> Unit,
) {
    val clearSelection: () -> Unit = { selectAll(emptyList()) }
    val preview: PreviewHold get() = gestures.preview
}

/**
 * Which of [messages] is open or selected; system back clears a selection. A tapped draft goes to
 * [openDraft] instead of opening. Rows in Scheduled never select, since nothing acts on them
 * there. [opening] opens its row as a tap would, marking it read when the saved behavior asks.
 */
@Composable
internal fun rememberInboxRows(
    messages: List<MailMessage>,
    actions: MessageActions?,
    openDraft: (MailMessage) -> Unit,
    opening: OpenRequest? = null,
): InboxRows {
    var openedIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var selectedIds by rememberSaveable { mutableStateOf(emptyList<List<String>>()) }
    val selected = remember(messages, selectedIds) { messages.filter { it.sourceRowIds in selectedIds } }
    val clearSelection = { selectedIds = emptyList() }
    val preview = rememberPreviewHold()
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = selected.isNotEmpty(),
        onBackCompleted = clearSelection,
    )
    LaunchedEffect(opening) {
        val request = opening ?: return@LaunchedEffect
        val row = messages.openedRow(listOf(request.id))
        if (row != null) actions?.opened(row)
        openedIds = listOf(request.id)
        preview.end()
        request.taken()
    }
    val moveChoice = rememberMoveChoice {}
    val gestures =
        rowGestures(
            actions,
            selected,
            moveChoice::choose,
            onToggle = { if (actions.selects()) selectedIds = selectedIds.toggled(it.sourceRowIds) },
            onSelect = { ids ->
                if (actions.selects()) selectedIds = messages.filter { it.id in ids }.map { it.sourceRowIds }
            },
            preview,
        ) { if (it.attributes.draft) openDraft(it) else openedIds = it.sourceRowIds }
    return InboxRows(
        messages.openedRow(openedIds),
        selected,
        messages.openedRow(preview.ids),
        gestures,
        moveChoice,
        selectAll = { rows -> selectedIds = rows.map { it.sourceRowIds } },
    ) { openedIds = emptyList() }
}

/** The selection the control panel shows while rows are selected, picking from [shown]; null otherwise. */
internal fun InboxRows.panelSelection(shown: List<MailMessage>): PanelSelection? =
    selected.size.takeIf { it > 0 }?.let { count ->
        PanelSelection(count, clearSelection, { selectAll(shown) }, selectionPicks(shown, selected, selectAll))
    }

/** Whether rows can be selected: everywhere but Scheduled, whose mail only its Read view edits or sends. */
internal fun MessageActions?.selects(): Boolean = this?.cleanup?.listRole?.invoke() != MailboxRole.Scheduled

/** A later body lookup must not expand a selection or an open message to more emails. */
internal fun List<MailMessage>.openedRow(ids: List<String>): MailMessage? {
    val id = ids.firstOrNull() ?: return null
    val row = firstOrNull { it.id == id }
    return row?.takeIf { ids.containsAll(it.sourceRowIds) }
        ?: firstNotNullOfOrNull { item -> item.shipmentPages.firstOrNull { it.id == id } }
}
