package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.core.Transition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens

/**
 * The [strips] from top to bottom, with a gap between those that take room, so a strip that is not
 * there leaves none. The gap over a strip opens with it, so what is above it does not jump. [onRoom]
 * gets their height, but not while [date] opens or closes its room: the page under them lays out
 * again for each new room, so it gets the final one once. When a date's strip goes, its room stays
 * until [page] changes, or text read to its end would drop.
 */
@Composable
internal fun ReadStripStack(
    date: Transition<*>,
    page: String,
    onRoom: (Dp) -> Unit,
    modifier: Modifier = Modifier,
    strips: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val report by rememberUpdatedState(onRoom)
    var height by remember { mutableIntStateOf(0) }
    val moving = date.currentState != date.targetState
    val room = remember(page) { StripRoom() }

    fun reportRoom(of: Int) = report(with(density) { room.under(of, dated = date.targetState != null).toDp() })
    // The last frame of a change may leave the height as it was, so its end reports too, and so does
    // a new page, which gives up the room kept for the one before.
    LaunchedEffect(moving, room) {
        if (moving) return@LaunchedEffect
        withFrameNanos {}
        reportRoom(height)
    }
    val measured =
        modifier.onSizeChanged {
            height = it.height
            if (date.currentState == date.targetState) reportRoom(it.height)
        }
    Layout(strips, measured) { measurables, constraints ->
        val gap = PageTokens.rowGap.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val shown = measurables.map { it.measure(loose) }.filter { it.height > 0 }
        val bottoms =
            shown.runningFold(0) { above, strip ->
                above + strip.height + if (above == 0) 0 else minOf(gap, strip.height)
            }
        layout(constraints.maxWidth, constraints.constrainHeight(bottoms.last())) {
            shown.zip(bottoms.drop(1)).forEach { (strip, bottom) -> strip.placeRelative(0, bottom - strip.height) }
        }
    }
}

/** The room to report under one page's strips. Callbacks alone read it, so it is no Compose state. */
private class StripRoom {
    private var dated = false
    private var last = 0
    private var least = 0

    /** For strips [height] pixels high, [dated] while a date's strip is among them. */
    fun under(
        height: Int,
        dated: Boolean,
    ): Int {
        if (this.dated && !dated) least = last
        this.dated = dated
        last = maxOf(height, least)
        return last
    }
}
