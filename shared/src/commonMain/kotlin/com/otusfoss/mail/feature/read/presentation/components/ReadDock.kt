package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import com.otusfoss.core.designsystem.mail.read.components.DockSlot
import com.otusfoss.core.designsystem.mail.read.components.MailDock
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.core.designsystem.mail.read.components.MailWords
import com.otusfoss.core.designsystem.shared.actionbar.components.barReach
import com.otusfoss.core.designsystem.shared.overlays.elements.Scrim
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.theme.motion.LocalMotionScale
import com.otusfoss.core.designsystem.theme.motion.Motion
import com.otusfoss.core.designsystem.theme.motion.MotionSpeed
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.content.ReadTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.overlays.ActionBarTokens
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.presentation.OpenPart
import com.otusfoss.mail.feature.read.presentation.PageBody

/**
 * What the card above the bar shows for the [page] at [index]: the [item] it is opened for, the [words]
 * for the rest, and the [list] that one of the words opened. It is [empty] for a mail that only says something.
 */
internal class DockParts(
    val page: MailMessage,
    val index: Int,
    val item: PageFact?,
    val words: List<MailWord>,
    val list: DockList?,
) {
    val empty: Boolean get() = item == null && words.isEmpty()
}

/** A list over the row of words: the page's [files], or the messages of its conversation while null. */
internal class DockList(
    val kind: OpenPart.Kind,
    val files: List<MailAttachment> = emptyList(),
)

/** What the card says about the page at [index], whichever kind of mail it is. */
@Composable
internal fun dockParts(
    lines: PageLines,
    index: Int,
): DockParts {
    val state = lines.state
    val page = state.pages[index]
    val body = state.bodies.body(page)
    // What a fact remembers, such as that its code had expired before, belongs to its page.
    val facts = key(page.id) { pageFacts(lines, page, index, body) }
    val files = pageFiles(lines, page, (body as? PageBody.Loaded)?.content).orEmpty()
    val list =
        when {
            files.size > 1 && lines.shows(page.id, OpenPart.Kind.Files) -> DockList(OpenPart.Kind.Files, files)
            lines.conversation && lines.shows(page.id, OpenPart.Kind.Messages) -> DockList(OpenPart.Kind.Messages)
            else -> null
        }
    // The words stay as they are while a finger pulls, so the one under it holds still.
    val words = pageWords(lines, page, index, body, facts.arranged(state.open).rest)
    return DockParts(page, index, facts.arranged(lines.shown).item, words, list)
}

/**
 * The card right above the bar with everything there is to do with the page on screen, for every kind of
 * mail alike. Its [parts] open upward over the page, on a tap or pulled up by the finger. One that is
 * looked at alone, such as an invite's day, dims the page and the bar, and a tap outside folds it. The
 * card moves as [chrome] says, over the bar's [padding]. A drag on it scrolls the page or turns to the
 * next one.
 */
@Composable
internal fun ReadDock(
    lines: PageLines,
    parts: DockParts,
    chrome: ReadChrome,
    padding: PaddingValues,
) {
    val state = lines.state
    val pull = lines.pull
    val alone = state.isBehindPart(parts.page)
    // A part being pulled dims with the finger.
    val pulled = (pull.held as? OpenPart)?.takeIf { it.owner == parts.page.id }
    val pulledAlone = pulled?.kind?.alone == true
    val now = if (alone) 1f else 0f
    val dimTo = if (pulled == null) now else lerp(now, if (pulledAlone) 1f else 0f, pull.share)
    val dim by animateFloatAsState(dimTo, if (pulled == null) motionTween() else snap(), label = "Dock dim")
    LaunchedEffect(parts.page.id, state.open) { pull.drop() }
    FollowDock(lines, parts.page, chrome)
    if (alone || dim > 0f) Scrim("Close", dim) { state.open = null }
    val shown = parts.orLast()
    if (parts.empty && chrome.fold() == 1f) return
    DisposableEffect(chrome.dock) { onDispose { chrome.dock.height = 0 } }
    val safeTop = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val gap = with(LocalDensity.current) { ActionBarTokens.barInset.roundToPx() }
    val moves =
        chrome.swipes.pages.scrollable(chrome.scroll.target, Orientation.Vertical, reverseDirection = true)
    // The box holds the drag, since one on the card itself would end as soon as the card is folded.
    Box(
        Modifier
            .belowControlPanel()
            .outOfReach { chrome.fold() == 1f }
            .standsOnBar(padding.barReach(), safeTop) {
                if (dim > 0f || pulledAlone) safeTop else chrome.header.resting
            }.padding(horizontal = ActionBarTokens.barSide)
            .onSizeChanged { chrome.dock.height = it.height + gap }
            .then(if (alone) Modifier else moves),
    ) { MailDock(chrome::fold, pull = pull) { DockContent(lines, shown) } }
}

/** These parts, or the last ones while there are none, so the card still holds them as it sinks behind the bar. */
@Composable
private fun DockParts.orLast(): DockParts {
    val last = remember { mutableStateOf(this) }
    SideEffect { if (!empty) last.value = this }
    return if (empty) last.value else this
}

@Composable
private fun DockContent(
    lines: PageLines,
    parts: DockParts,
) {
    val page = parts.page
    Column {
        Column(Modifier.weight(1f, fill = false)) {
            DockSlot(parts.item?.let { page to it }, { (page, fact) -> lines.itemKey(page, fact) }) { (page, fact) ->
                PageItem(lines, page, fact)
            }
            DockSlot(
                parts.list?.let { parts to it },
                { (parts, list) -> parts.page.id to list.kind },
            ) { (parts, list) ->
                when (list.kind) {
                    OpenPart.Kind.Files -> PageFileRows(lines, parts.page, list.files)
                    else -> PageMessages(lines, parts.index)
                }
            }
        }
        DockSlot(parts.words.ifEmpty { null }, { Unit }) { MailWords(it) }
    }
}

/** Keeps the room under [page] as tall as its card, but for what is open in it. */
@Composable
private fun FollowDock(
    lines: PageLines,
    page: MailMessage,
    chrome: ReadChrome,
) {
    val state = lines.state
    val isOpen = { state.open != null || lines.pull.held != null }
    val opening = animateFloatAsState(if (isOpen()) 1f else 0f, motionTween(), label = "Dock open")
    val turnMillis = Motion.millis(MotionSpeed.Normal, LocalMotionScale.current)
    LaunchedEffect(page.id) {
        chrome.dock.follow(page, turnMillis) { isOpen() || opening.value > 0f }
    }
}

/** Puts what is [gone] under the window, where it stops no touch but still gets the rest of a drag that began on it. */
private fun Modifier.outOfReach(gone: () -> Boolean): Modifier =
    layout { measurable, constraints ->
        val page = measurable.measure(constraints)
        layout(page.width, page.height) { page.place(0, if (gone()) page.height else 0) }
    }

/**
 * Puts a card on the bar, [bottom] above the page's end, with the room up to a gap under [top]. A short
 * screen still gives it [ReadTokens.dockRoom], but never more than it has under [safeTop].
 */
private fun Modifier.standsOnBar(
    bottom: Dp,
    safeTop: Dp,
    top: () -> Dp,
): Modifier =
    layout { measurable, constraints ->
        val end = constraints.maxHeight - bottom.roundToPx()
        val most = end - (safeTop + PageTokens.pageInset).roundToPx()
        val room = end - (top() + PageTokens.pageInset).roundToPx()
        val height = maxOf(room, minOf(ReadTokens.dockRoom.roundToPx(), most)).coerceAtLeast(0)
        val card = measurable.measure(constraints.copy(minHeight = 0, maxHeight = height))
        layout(constraints.maxWidth, constraints.maxHeight) { card.place(0, end - card.height) }
    }
