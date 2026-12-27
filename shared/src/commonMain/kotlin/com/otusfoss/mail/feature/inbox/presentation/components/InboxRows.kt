package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import com.otusfoss.mail.core.messages.domain.listing
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.components.MoveChoice
import com.otusfoss.mail.core.messages.presentation.components.rememberMoveChoice
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.presentation.OpenRequest

/**
 * The open message, the selected rows, the row whose [preview] is open, [previewed], and the row
 * gestures that change them; [selectAll] selects the rows given. [sheets] are what a row or its
 * preview opens over the list.
 */
internal class InboxRows(
    val opened: MailMessage?,
    val selected: List<MailMessage>,
    val previewed: MailMessage?,
    val gestures: RowGestures,
    val sheets: RowSheets,
    val selectAll: (List<MailMessage>) -> Unit,
    val close: () -> Unit,
) {
    val clearSelection: () -> Unit = { selectAll(emptyList()) }
    val preview: PreviewHold get() = gestures.preview
}

/** The sheets a row opens over the list: Move to for its swipe or preview, and the date sheet for its pill. */
internal class RowSheets(
    val move: MoveChoice,
    val date: DateChoice,
)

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
    val opensDraft = { draft: MailMessage ->
        actions?.reminders?.opened(draft)
        openDraft(draft)
    }
    LaunchedEffect(opening) {
        val request = opening ?: return@LaunchedEffect
        val row = messages.openedRow(listOf(request.id))
        if (row?.attributes?.draft == true) {
            opensDraft(row)
        } else {
            if (row != null) actions?.opened(row)
            openedIds = listOf(request.id)
        }
        preview.end()
        request.taken()
    }
    // Rows choose a folder for the whole selection or with nothing selected, so a choice always ends it.
    val move = rememberMoveChoice(clearSelection)
    val sheets = remember(move) { RowSheets(move, DateChoice()) }
    val gestures =
        rowGestures(
            actions,
            selected,
            sheets,
            onToggle = { if (actions.selects()) selectedIds = selectedIds.toggled(it.sourceRowIds) },
            onSelect = { ids ->
                if (actions.selects()) selectedIds = messages.filter { it.id in ids }.map { it.sourceRowIds }
            },
            preview,
        ) { if (it.attributes.draft) opensDraft(it) else openedIds = it.sourceRowIds }
    val previewed = messages.openedRow(preview.ids)
    SideEffect { preview.follow(previewed) }
    return InboxRows(
        rememberOpenedRow(messages, openedIds),
        selected,
        previewed,
        gestures,
        sheets,
        selectAll = { rows -> selectedIds = rows.map { it.sourceRowIds } },
    ) { openedIds = emptyList() }
}

/**
 * A selected row that leaves what [listed] shows for [search] leaves the selection, so it neither
 * comes back selected nor is acted on out of sight. Only a row seen selected can leave, so a
 * restored selection waits for its rows to load.
 */
@Composable
internal fun InboxRows.KeepSelectionListed(
    listed: ListedMail,
    search: InboxSearch,
) {
    var seen by remember { mutableStateOf(emptySet<List<String>>()) }
    SideEffect {
        if (selected.isEmpty() && seen.isEmpty()) return@SideEffect
        val shown = listed.matching(search).map { it.sourceRowIds }.toSet()
        val kept = selected.filter { it.sourceRowIds in shown }
        val keptIds = kept.map { it.sourceRowIds }.toSet()
        if (!keptIds.containsAll(seen)) selectAll(kept)
        seen = keptIds
    }
}

/**
 * The selection the control panel shows while rows are selected; null otherwise. It picks from the rows
 * [search] leaves in the list, so a saved view never selects mail it hides.
 */
internal fun InboxRows.panelSelection(
    listed: ListedMail,
    search: InboxSearch,
): PanelSelection? {
    if (selected.isEmpty()) return null
    val shown = listed.matching(search)
    return PanelSelection(
        selected.size,
        clearSelection,
        { selectAll(shown) },
        selectionPicks(shown, selected, selectAll),
    )
}

/** Whether rows can be selected: everywhere but Scheduled, whose mail only its Read view edits or sends. */
internal fun MessageActions?.selects(): Boolean = this?.cleanup?.listRole?.invoke() != MailboxRole.Scheduled

/** The open row of [messages], which stays the one the user opened while its conversation is listed. */
@Composable
private fun rememberOpenedRow(
    messages: List<MailMessage>,
    ids: List<String>,
): MailMessage? {
    var last by remember { mutableStateOf<MailMessage?>(null) }
    val row = messages.openedRow(ids, last)
    SideEffect { last = row }
    return row
}

/**
 * A later body lookup must not expand a selection or an open message to more emails. A reply moves
 * the conversation to a new row, and then the message [last] shown stays open, without the reply,
 * so filing it never takes along mail the user has not seen.
 */
internal fun List<MailMessage>.openedRow(
    ids: List<String>,
    last: MailMessage? = null,
): MailMessage? {
    val id = ids.firstOrNull() ?: return null
    val row = firstOrNull { it.id == id }
    return row?.takeIf { ids.containsAll(it.sourceRowIds) }
        ?: firstNotNullOfOrNull { item -> item.shipmentPages.firstOrNull { it.id == id } }
        ?: last?.takeIf { it.id == id && listing(it.location.accountId, it.emailId) != null }
}
