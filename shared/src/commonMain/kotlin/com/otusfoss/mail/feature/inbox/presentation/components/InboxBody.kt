package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_inbox
import com.otusfoss.core.designsystem.resources.symbol_search
import com.otusfoss.core.designsystem.shared.feedback.components.EmptyState
import com.otusfoss.core.designsystem.shared.feedback.elements.RefreshIndicator
import com.otusfoss.core.designsystem.shared.rows.components.dragToSelect
import com.otusfoss.core.designsystem.shared.rows.components.entryNeighbors
import com.otusfoss.core.designsystem.shared.rows.components.rowSelection
import com.otusfoss.core.designsystem.shared.swipe.components.SwipeActions
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import com.otusfoss.core.designsystem.theme.tokens.rows.InboxTokens
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.actions.ActionSubject
import com.otusfoss.mail.core.messages.presentation.actions.MoveOptions
import com.otusfoss.mail.core.messages.presentation.actions.swipe
import com.otusfoss.mail.core.messages.presentation.components.mailToday
import com.otusfoss.mail.core.messages.presentation.icon
import com.otusfoss.mail.core.settings.presentation.icon
import com.otusfoss.mail.feature.inbox.presentation.ConversationRowModel
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import com.otusfoss.mail.feature.inbox.presentation.InboxStatus
import com.otusfoss.mail.feature.inbox.presentation.ListFrame
import com.otusfoss.mail.feature.inbox.presentation.conversationRow

@Composable
internal fun InboxBody(
    messages: List<MailMessage>,
    listState: LazyListState,
    dateFormatter: DateFormatter,
    gestures: RowGestures,
    frame: ListFrame,
    status: InboxStatus,
    emptyContent: @Composable () -> Unit,
) {
    val mixed = rememberMixedAddresses(messages, frame.look.own, frame.narrowed)
    if (messages.isEmpty()) {
        Column(Modifier.padding(top = frame.topInset)) {
            Column(Modifier.animateContentSize(motionTween())) {
                if (frame.strips.isNotEmpty()) Spacer(Modifier.height(InboxTokens.pageInset))
                frame.strips.forEach { ListStripBanner(it) }
            }
            Box(Modifier.padding(horizontal = InboxTokens.pageInset)) { emptyContent() }
        }
    } else {
        ConversationList(messages, listState, dateFormatter, gestures, frame, status, mixed)
    }
}

@Composable
private fun ConversationList(
    messages: List<MailMessage>,
    listState: LazyListState,
    dateFormatter: DateFormatter,
    gestures: RowGestures,
    frame: ListFrame,
    status: InboxStatus,
    mixed: Boolean,
) {
    val today = mailToday()
    val ids = remember(messages) { messages.map { it.id } }
    val currentMessages by rememberUpdatedState(messages)
    val currentIds by rememberUpdatedState(ids)
    val currentGestures by rememberUpdatedState(gestures)
    val selectionSwipe = rememberSelectionSwipe { currentGestures.onSelect(emptySet()) }
    LazyColumn(
        Modifier.fillMaxSize().dragToSelect(
            listState,
            ids = { currentIds },
            selectedIds = { currentGestures.selectedIds },
            startsAt = { id -> currentMessages.none { it.id == id && currentGestures.previews(it) } },
        ) { currentGestures.onSelect(it) },
        state = listState,
        contentPadding =
            PaddingValues(
                top = InboxTokens.pageInset + frame.topInset,
                bottom = InboxTokens.pageInset + frame.bottomInset,
            ),
        verticalArrangement = Arrangement.spacedBy(EntryTokens.gap),
    ) {
        listNotices(status, frame)
        itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
            val model =
                remember(message, frame.look, dateFormatter, today, mixed) {
                    conversationRow(message, frame.look, dateFormatter, today, mixed)
                }
            ConversationItem(message, model, ids, index, gestures, selectionSwipe)
        }
        if (status.loadingMore) loadingMoreFooter()
    }
}

private fun LazyListScope.listNotices(
    status: InboxStatus,
    frame: ListFrame,
) {
    val notice = status.notice
    if (notice != null) {
        item(key = NOTICE_KEY) {
            Text(
                notice,
                Modifier.padding(horizontal = InboxTokens.pageInset + InboxTokens.rowPadding),
                color = OtusColors.text2,
                fontSize = InboxTokens.metadataSize,
            )
        }
    }
    items(frame.strips, key = { "$STRIP_KEY${it.id}" }) { strip ->
        ListStripBanner(strip, Modifier.animateItem(motionTween(), motionTween(), motionTween()))
    }
    val nudge = frame.nudge
    if (nudge != null) {
        item(key = NUDGE_KEY) {
            ListNudgeCard(nudge, Modifier.animateItem(motionTween(), motionTween(), motionTween()))
        }
    }
}

/** The pull-to-refresh spinner under the last row while the next page loads. */
private fun LazyListScope.loadingMoreFooter() {
    item(key = LOADING_MORE_KEY) {
        Box(Modifier.fillMaxWidth().padding(InboxTokens.pageInset), contentAlignment = Alignment.Center) {
            RefreshIndicator(progress = { 1f }, refreshing = true)
        }
    }
}

/**
 * A conversation's row with its swipes, grouped with the rows around it and joined to selected
 * neighbors while the list is selecting. A selected row's swipe acts on every selected row, which
 * slide with it through [selectionSwipe]; see [RowGestures.swiped].
 */
@Composable
private fun LazyItemScope.ConversationItem(
    message: MailMessage,
    model: ConversationRowModel,
    ids: List<String>,
    index: Int,
    gestures: RowGestures,
    selectionSwipe: SelectionSwipe,
) {
    val selection = rowSelection(ids, index, gestures.selectedIds)
    val actions = gestures.actions
    val swipes = actions?.saved?.invoke()
    val subject =
        gestures
            .swiped(
                message,
            )?.let { ActionSubject(actions, it, moves = MoveOptions(gestures.chooseFolder)) }
    val selected = message.id in gestures.selectedIds
    val onDone = if (selected) selectionSwipe::acted else ({})
    SwipeActions(
        startToEnd = swipes?.let { subject?.swipe(it.startToEnd, onDone) },
        endToStart = swipes?.let { subject?.swipe(it.endToStart, onDone) },
        modifier = Modifier.animateItem(motionTween(), motionTween(), motionTween()),
        // The swipe insets the row itself, so its accent band reaches the screen edges.
        edgeInset = PaddingValues(horizontal = InboxTokens.pageInset),
        // A swiped row the list keeps, such as one moved but still matching a search, settles once it changes.
        settledBy = message,
        group = selectionSwipe.group.takeIf { selected },
    ) {
        ConversationRow(
            message,
            model,
            Modifier.placesPreview(gestures.preview, message),
            selection = selection,
            neighbors = entryNeighbors(index, ids.size),
            hold = gestures.hold(message),
            onCodeCopied = { gestures.codeCopied(message, model.read) },
        ) { gestures.tap(message) }
    }
}

private const val STRIP_KEY = "strip-"
private const val NUDGE_KEY = "folder-color-nudge"
private const val NOTICE_KEY = "load-notice"
private const val LOADING_MORE_KEY = "loading-more"

@Composable
internal fun InboxEmptyState(
    context: InboxContext,
    searching: Boolean,
    hasMessages: Boolean,
    filtered: Boolean,
    status: InboxStatus,
    onReset: () -> Unit,
    onRefresh: () -> Unit,
) {
    if (status.busy) {
        // A filtered list keeps searching later pages, so an empty one is not a final answer yet.
        if (filtered) {
            EmptyState("Searching mail", null, Res.drawable.symbol_search)
        } else {
            EmptyState("Loading mail", "Fetching messages from your accounts.", Res.drawable.symbol_inbox)
        }
        return
    }
    if (!hasMessages && status.notice != null) {
        EmptyState(
            "Couldn't load mail",
            status.notice,
            Res.drawable.symbol_inbox,
            actionLabel = "Try again",
            onAction = onRefresh,
        )
        return
    }
    EmptyState(
        title =
            when {
                searching && !hasMessages -> "Nothing to search yet"
                filtered -> "No matching mail"
                else -> context.emptyTitle
            },
        description =
            when {
                hasMessages -> null
                status.connected -> context.emptyHint
                else -> "Connect an account in Settings to see your mail."
            },
        icon = if (searching) Res.drawable.symbol_search else Res.drawable.symbol_inbox,
        actionLabel = "Clear search and filters".takeIf { filtered },
        onAction = onReset,
    )
}
