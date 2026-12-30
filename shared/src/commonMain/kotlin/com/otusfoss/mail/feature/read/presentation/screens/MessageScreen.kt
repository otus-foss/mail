package com.otusfoss.mail.feature.read.presentation.screens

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.core.designsystem.mail.read.components.rememberDockPull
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
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadState
import com.otusfoss.mail.feature.read.presentation.components.InviteCalendarSheet
import com.otusfoss.mail.feature.read.presentation.components.PageLines
import com.otusfoss.mail.feature.read.presentation.components.ReadActionBar
import com.otusfoss.mail.feature.read.presentation.components.ReadChrome
import com.otusfoss.mail.feature.read.presentation.components.ReadDock
import com.otusfoss.mail.feature.read.presentation.components.ReadEdges
import com.otusfoss.mail.feature.read.presentation.components.ReadFileOverlay
import com.otusfoss.mail.feature.read.presentation.components.ReadLineSource
import com.otusfoss.mail.feature.read.presentation.components.ReadPages
import com.otusfoss.mail.feature.read.presentation.components.ReadParts
import com.otusfoss.mail.feature.read.presentation.components.ReadQuickView
import com.otusfoss.mail.feature.read.presentation.components.ReadSheets
import com.otusfoss.mail.feature.read.presentation.components.ReadTop
import com.otusfoss.mail.feature.read.presentation.components.ReadTopText
import com.otusfoss.mail.feature.read.presentation.components.dateReminder
import com.otusfoss.mail.feature.read.presentation.components.dockParts
import com.otusfoss.mail.feature.read.presentation.components.pageExtras
import com.otusfoss.mail.feature.read.presentation.components.rememberLineActions
import com.otusfoss.mail.feature.read.presentation.components.rememberPageLook
import com.otusfoss.mail.feature.read.presentation.components.rememberReadActions
import com.otusfoss.mail.feature.read.presentation.components.rememberReadChrome
import com.otusfoss.mail.feature.read.presentation.components.rememberReadMenu
import com.otusfoss.mail.feature.read.presentation.openPulled
import kotlinx.coroutines.launch

/**
 * An open message or conversation as a page over the list. Each message of the conversation is a
 * page, newest first. Filing acts on the whole conversation and closes the page first, while
 * replies and the ⋯ menu's message entries follow the page on screen. What there is to do with a page
 * is on a card above the bar, which makes way while the page is read. A change the server refuses says so
 * in a toast. A PDF or image opens in a viewer over the mail. Back closes the viewer, then folds the
 * message list or an invite's day, then the details, then runs [onClose]. The details, the page on
 * screen, and the viewed file survive a recreated screen.
 */
@Composable
fun MessageScreen(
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
    SideEffect { state.shownId = page.id }
    val confirmation = rememberConfirmation()
    val look = rememberPageLook(read, state, message)
    val act = rememberLineActions(read, state)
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
    val pull = rememberDockPull(state::openPulled)
    val lines = PageLines(state, source, act, look, parts.dateReminder(readActions.subject), turnTo, pull)
    val dock = dockParts(lines, index)
    ReadFileOverlay(parts, act) {
        PageSurface {
            val chrome = rememberReadChrome(state, page, pager, barPadding, withDock = !dock.empty)
            ActionBarHost(
                bar = readActions.bar?.let { bar -> { ReadActionBar(bar, page, read.replies.own, parts::perform) } },
                // The control panel draws behind the status bar and pads itself.
                Modifier.belowControlPanel(),
                fades = false,
            ) { padding ->
                SideEffect { barPadding = padding }
                ReadLayout(parts, ReadLayoutState(index, menu, lines, chrome), padding)
            }
            // Over the bar too, which dims with the page behind an open part.
            ReadDock(lines, dock, chrome, barPadding)
        }
    }
    ReadSheets(parts, look)
    act.invites.of(page.id)?.let { InviteCalendarSheet(it) }
    confirmation.Dialog()
    actions?.let { moveChoice.Sheet(it) }
}

/**
 * Where the Read view's layout stands: the page at [index], the ⋯ [menu], every page's [lines], and the
 * [chrome] over them.
 */
private class ReadLayoutState(
    val index: Int,
    val menu: List<OptionsItem>,
    val lines: PageLines,
    val chrome: ReadChrome,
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
    val chrome = layout.chrome
    val expansion = chrome.expansion
    // A screen reader finds only what covers the page, not the page under it.
    val covered = expansion.expanded || state.isBehindPart(page)
    val bar = padding.calculateBottomPadding()
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        ReadPages(
            chrome.swipes,
            lines,
            parts.read.loads.content,
            { expansion.expandTo(GROWN_LAST_STOP) },
            Modifier.fillMaxSize().then(chrome.swipes.pages).hiddenWhen(covered),
        ) { shown ->
            val dock = with(density) { chrome.dock.under(shown).toDp() }
            PaddingValues(top = chrome.header.resting, bottom = bar + dock)
        }
        ReadEdges(chrome, bar)
        ReadTop(
            parts,
            ReadTopText(page, date, layout.menu),
            ReadQuickView(expansion, lines.look, chrome.quickHeight),
            lines.act,
            chrome.header,
            chrome::collapse,
        )
    }
    lines.act.leaving?.let { UnsubscribeWebPrompt(it, lines.act.openLink) }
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
    val updates = message.localPages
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
