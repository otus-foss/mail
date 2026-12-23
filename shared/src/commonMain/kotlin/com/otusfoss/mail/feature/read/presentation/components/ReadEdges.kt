package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.otusfoss.core.designsystem.mail.read.components.ContextLines
import com.otusfoss.core.designsystem.shared.pages.elements.EdgeFade
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.content.ReadTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.feature.read.presentation.PageScroll
import kotlin.math.roundToInt

/**
 * What the page at [index], scrolled to [scroll], runs under: its text fades out before the header,
 * which ends at [headerBottom], and before the bar, [bottom] tall. While [pinned], the history line
 * stays under the header, so another message is one tap away in the middle of a long one.
 */
@Composable
internal fun BoxScope.ReadEdges(
    lines: PageLines,
    index: Int,
    scroll: PageScroll,
    headerBottom: FloatState,
    pinned: Boolean,
    bottom: Dp,
    modifier: Modifier = Modifier,
) {
    val pin by animateFloatAsState(if (pinned) 1f else 0f, motionTween(), label = "Pinned history")
    EdgeFade(
        Modifier
            .graphicsLayer {
                // At the top nothing is under the header yet, and the lines rest where the fade would be.
                val above = scroll.point.aboveText ?: Float.POSITIVE_INFINITY
                alpha = (above / PageTokens.edgeFade.toPx()).coerceIn(0f, 1f)
            }.layout { measurable, constraints ->
                val line = (PageTokens.pageInset + ReadTokens.lineHeight).toPx() * pin
                val height = (headerBottom.floatValue + line + PageTokens.edgeFade.toPx()).roundToInt()
                val fade = measurable.measure(Constraints.fixed(constraints.maxWidth, height))
                layout(fade.width, fade.height) { fade.place(0, 0) }
            },
    )
    EdgeFade(Modifier.align(Alignment.BottomCenter).height(bottom + PageTokens.edgeFade), atBottom = true)
    if (pin == 0f) return
    ContextLines(
        modifier
            .graphicsLayer { alpha = pin }
            .layout { measurable, constraints ->
                val line = measurable.measure(constraints)
                layout(line.width, line.height) { line.place(IntOffset(0, headerBottom.floatValue.roundToInt())) }
            }.padding(PageTokens.pageInset)
            .scrollable(scroll.target, Orientation.Vertical, reverseDirection = true),
    ) { HistoryLine(lines, index) }
}
