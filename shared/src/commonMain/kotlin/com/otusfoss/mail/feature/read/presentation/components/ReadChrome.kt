package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.otusfoss.core.designsystem.shared.panels.components.PanelExpansion
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.presentation.HeaderShrink
import com.otusfoss.mail.feature.read.presentation.PageScroll
import com.otusfoss.mail.feature.read.presentation.ReadState

/**
 * What floats over the Read view's pages and moves with them: the control panel, as tall as [header] says,
 * and the card above the bar, in its [dock] room. Both make way as the page on screen scrolls down by
 * [scroll]. The panel's [expansion] opens it over the page, and [quickHeight] sets its first open stop.
 * [swipes] turn the pages.
 */
internal class ReadChrome(
    val header: HeaderRoom,
    val dock: DockRoom,
    val scroll: PageScroll,
    val swipes: ReadSwipes,
    val expansion: PanelExpansion,
    val quickHeight: MutableState<Dp?>,
    private val moves: ChromeMoves,
) {
    /** How far the header is shrunk, from 0 to 1. */
    fun collapse(): Float = moves.header.value

    /**
     * How far the card is behind the bar, from 0 to 1: while there is none, while the page is read, and
     * while the panel is open, which reaches down to the bar.
     */
    fun fold(): Float = maxOf(1f - moves.presence.value, moves.fold.value, expansion.position.coerceIn(0f, 1f))

    /** How far up from the bar the card stands now, with the gap under it, in pixels. */
    fun lift(): Float = dock.height * (1f - fold())
}

/** How far the [header] shrank, the card's [fold] for reading, and its [presence], each from 0 to 1. */
internal class ChromeMoves(
    val header: State<Float>,
    val fold: State<Float>,
    val presence: State<Float>,
)

/** The [ReadChrome] over [page], one of [pager]'s, above the bar's [padding], [withDock] while there is a card. */
@Composable
internal fun rememberReadChrome(
    state: ReadState,
    page: MailMessage,
    pager: PagerState,
    padding: PaddingValues,
    withDock: Boolean,
): ReadChrome {
    val header = remember { HeaderRoom() }
    val dock = remember { DockRoom() }
    val quickHeight = remember { mutableStateOf<Dp?>(null) }
    val scroll = state.scroll(page)
    val shrink = rememberHeaderShrink(scroll)
    val moves =
        ChromeMoves(
            animateFloatAsState(if (shrink.small) 1f else 0f, motionTween(), label = "Header"),
            // A part left open does not come back with the card.
            animateFloatAsState(if (shrink.folded) 1f else 0f, motionTween(), label = "Dock fold") { fold ->
                if (fold == 1f) state.open = null
            },
            animateFloatAsState(if (withDock) 1f else 0f, motionTween(), label = "Dock"),
        )
    val expansion = rememberReadExpansion(quickHeight.value, readDetailsHeight(header.resting, padding))
    return ReadChrome(header, dock, scroll, rememberReadSwipes(pager), expansion, quickHeight, moves)
}

/** What makes way as the page follows [scroll]; another page starts with all of it. */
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
