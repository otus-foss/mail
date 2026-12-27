package com.otusfoss.mail.feature.read.presentation.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsItem
import com.otusfoss.core.designsystem.shared.overlays.components.rememberConfirmation
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.shared.pages.elements.PageSurface
import com.otusfoss.core.designsystem.shared.pages.elements.hiddenWhen
import com.otusfoss.core.designsystem.shared.panels.components.GROWN_LAST_STOP
import com.otusfoss.core.designsystem.theme.motion.MotionCurve
import com.otusfoss.core.designsystem.theme.motion.MotionSpeed
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.withContent
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.actions.offer
import com.otusfoss.mail.core.messages.presentation.components.rememberMoveChoice
import com.otusfoss.mail.core.messages.presentation.shortLabel
import com.otusfoss.mail.core.newsletters.presentation.components.UnsubscribeWebPrompt
import com.otusfoss.mail.feature.read.domain.ConversationPages
import com.otusfoss.mail.feature.read.presentation.HeaderShrink
import com.otusfoss.mail.feature.read.presentation.PageScroll
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadState
import com.otusfoss.mail.feature.read.presentation.components.GrownLineOverlay
import com.otusfoss.mail.feature.read.presentation.components.HeaderRoom
import com.otusfoss.mail.feature.read.presentation.components.InviteCalendarSheet
import com.otusfoss.mail.feature.read.presentation.components.PageLines
import com.otusfoss.mail.feature.read.presentation.components.ReadActionBar
import com.otusfoss.mail.feature.read.presentation.components.ReadEdges
import com.otusfoss.mail.feature.read.presentation.components.ReadLineSource
import com.otusfoss.mail.feature.read.presentation.components.ReadPages
import com.otusfoss.mail.feature.read.presentation.components.ReadParts
import com.otusfoss.mail.feature.read.presentation.components.ReadQuickView
import com.otusfoss.mail.feature.read.presentation.components.ReadSheets
import com.otusfoss.mail.feature.read.presentation.components.ReadTop
import com.otusfoss.mail.feature.read.presentation.components.ReadTopText
import com.otusfoss.mail.feature.read.presentation.components.dateReminder
import com.otusfoss.mail.feature.read.presentation.components.pageExtras
import com.otusfoss.mail.feature.read.presentation.components.pageFiles
import com.otusfoss.mail.feature.read.presentation.components.readDetailsHeight
import com.otusfoss.mail.feature.read.presentation.components.rememberLineActions
import com.otusfoss.mail.feature.read.presentation.components.rememberPageLook
import com.otusfoss.mail.feature.read.presentation.components.rememberReadActions
import com.otusfoss.mail.feature.read.presentation.components.rememberReadExpansion
import com.otusfoss.mail.feature.read.presentation.components.rememberReadMenu
import com.otusfoss.mail.feature.read.presentation.components.rememberReadSwipes
import com.otusfoss.mail.feature.read.presentation.saver
import kotlinx.coroutines.launch

/**
 * An open message or conversation as a page over the list. Each message of the conversation is a
 * page, newest first. Filing acts on the whole conversation and closes the page first, while
 * replies and the ⋯ menu's message entries follow the page on screen. What the app knows about a page
 * shows above its text and scrolls away with it. A change the server refuses says so in a toast.
 * Back folds the message list or an invite's day, then the details, then runs [onClose]. The
 * details and the page on screen, with its open files and a text page's scroll, survive a recreated
 * screen. Another message starts the screen over, so no sheet or question left open acts on the one
 * before.
 */
@Composable
fun MessageScreen(
    message: MailMessage,
    actions: MessageActions?,
    read: ReadContext,
    onClose: () -> Unit,
) = key(message.id) { OpenMessage(message, actions, read, onClose) }

@Composable
private fun OpenMessage(
    message: MailMessage,
    actions: MessageActions?,
    read: ReadContext,
    onClose: () -> Unit,
) {
    val state = rememberSaveable(message.id, saver = ReadState.saver(message)) { ReadState(message) }
    val pager = rememberPagerState { state.pages.size }
    ObserveConversation(message, read, state, pager)
    ToastFailures(read)
    NavigationBackHandler(
        state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None),
        onBackCompleted = { if (!state.back()) onClose() },
    )
    val moveChoice = rememberMoveChoice { onClose() }
    val parts = ReadParts(message, actions, read, state, moveChoice, onClose)
    val index = pager.currentPage.coerceIn(0, state.pages.lastIndex)
    val page = state.pages[index].withContent(parts.content(state.pages[index]))
    // Until the pages load, the only page is the row's, which must not replace the one a recreated screen returns to.
    SideEffect { if (state.loaded) state.shownId = page.id }
    val confirmation = rememberConfirmation()
    val look = rememberPageLook(read, state, message)
    val act = rememberLineActions(read)
    val readActions = rememberReadActions(parts, page, parts.pageExtras(page, look, act), look.folders)
    val menu =
        rememberReadMenu(parts, look, readActions, page, index) { action ->
            confirmation.run(action.confirm) { parts.perform(action) }
        }
    val today = read.display.today()
    var barPadding by remember { mutableStateOf(PaddingValues()) }
    val turnTo = rememberPageTurn(pager)
    val delete =
        readActions.subject.offer(MailAction.Trash)?.let { action ->
            { confirmation.run(action.confirm) { parts.perform(action) } }
        }
    val source = ReadLineSource(parts.row, look.folders, read.replies.own, today, delete)
    val lines = PageLines(state, source, act, look, parts.dateReminder(readActions.subject), turnTo)
    PageSurface {
        ActionBarHost(
            bar = readActions.bar?.let { bar -> { ReadActionBar(bar, page, read.replies.own, parts::perform) } },
            // The control panel draws behind the status bar and pads itself.
            Modifier.belowControlPanel(),
            fades = false,
        ) { padding ->
            SideEffect { barPadding = padding }
            ReadLayout(parts, ReadLayoutState(pager, index, menu, lines), padding)
        }
        // Over the bar too, which dims with the page behind it.
        GrownLineOverlay(lines, index, barPadding)
    }
    ReadSheets(parts, look)
    act.invites.of(page.id)?.let { InviteCalendarSheet(it) }
    confirmation.Dialog()
    actions?.let { moveChoice.Sheet(it) }
}

/** Where the Read view's layout stands: the [pager] on the page at [index], the ⋯ [menu], and every page's [lines]. */
private class ReadLayoutState(
    val pager: PagerState,
    val index: Int,
    val menu: List<OptionsItem>,
    val lines: PageLines,
)

/**
 * The pages over the whole screen, with the header floating over their top, above the bar's
 * [padding]. A page leaves room for both around its text, so it scrolls clear of them while using
 * the space around them. The header shrinks while the page scrolls down and returns as it scrolls up.
 */
@Composable
private fun ReadLayout(
    parts: ReadParts,
    layout: ReadLayoutState,
    padding: PaddingValues,
) {
    val state = parts.state
    val lines = layout.lines
    val page = state.pages[layout.index]
    val date = LocalDateFormatter.current.shortLabel(page.received, lines.source.today)
    val header = remember { HeaderRoom() }
    val scroll = state.scroll(page)
    val shrink = rememberHeaderShrink(scroll)
    val collapse = animateFloatAsState(if (shrink.small) 1f else 0f, motionTween(), label = "Header")
    val quickHeight = remember { mutableStateOf<Dp?>(null) }
    val expansion = rememberReadExpansion(quickHeight.value, readDetailsHeight(header.resting, padding))
    // A screen reader finds only what covers the page, not the page under it.
    val covered = expansion.expanded || state.grown != null
    val bar = padding.calculateBottomPadding()
    Box(Modifier.fillMaxSize()) {
        val swipes = rememberReadSwipes(layout.pager)
        ReadPages(
            swipes,
            lines,
            parts.read.loads.content,
            { expansion.expandTo(GROWN_LAST_STOP) },
            Modifier.fillMaxSize().then(swipes.pages).hiddenWhen(covered),
            PaddingValues(top = header.resting, bottom = bar),
        )
        val files = pageFiles(lines, page, parts.content(page))
        ReadEdges(
            lines,
            layout.index,
            scroll,
            header.bottom,
            pinned = shrink.returned && (lines.conversation || files != null),
            bar,
            Modifier.hiddenWhen(covered),
        )
        ReadTop(
            parts,
            ReadTopText(page, date, layout.menu),
            ReadQuickView(expansion, lines.look, quickHeight),
            lines.act,
            header,
            collapse::value,
        )
    }
    lines.act.leaving?.let { UnsubscribeWebPrompt(it, lines.act.openLink) }
}

/** The header's [HeaderShrink] as the page follows [scroll]; another page starts with the full header. */
@Composable
private fun rememberHeaderShrink(scroll: PageScroll): HeaderShrink {
    val density = LocalDensity.current
    val shrink =
        remember(density) {
            with(density) { HeaderShrink(PanelTokens.collapseDistance.toPx(), PageTokens.pageInset.toPx()) }
        }
    LaunchedEffect(shrink, scroll) {
        shrink.reset()
        snapshotFlow { scroll.point }.collect(shrink::follow)
    }
    return shrink
}

/** Turns [pager] to a tapped page, which arrives like a swiped one, on the design system's easing. */
@Composable
private fun rememberPageTurn(pager: PagerState): (Int) -> Unit {
    val scope = rememberCoroutineScope()
    val turn = motionTween<Float>(MotionSpeed.Normal, MotionCurve.Enter)
    return { page -> scope.launch { pager.animateScrollToPage(page, animationSpec = turn) } }
}

/** Says in a toast that a change was refused, since the list's own notice is under the open mail. */
@Composable
private fun ToastFailures(read: ReadContext) {
    val edits = read.services.edits ?: return
    LaunchedEffect(edits) { edits.failures.collect { read.effects.toasts.show(ToastMessage(it)) } }
}

@Composable
private fun ObserveConversation(
    message: MailMessage,
    read: ReadContext,
    state: ReadState,
    pager: PagerState,
) {
    val edits = read.services.edits
    val updates = message.shipmentPages
    LaunchedEffect(message.id, updates.map { it.id }) {
        val checkpoint = edits?.checkpoint()
        val found =
            if (updates.isEmpty()) read.loads.pages.load(message) else ConversationPages(updates, complete = true)
        state.showPages(found, checkpoint?.let(edits::since).orEmpty())?.let { pager.scrollToPage(it) }
    }
    LaunchedEffect(message.id, updates.isEmpty()) {
        state.muted = if (updates.isEmpty()) edits?.isMuted(message) else null
    }
    DisposableEffect(state, edits) {
        val stop = edits?.observe(state)
        onDispose { stop?.invoke() }
    }
}
