package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.otusfoss.core.designsystem.mail.read.components.MailWords
import com.otusfoss.core.designsystem.shared.actionbar.elements.BarFade
import com.otusfoss.core.designsystem.shared.pages.elements.EdgeFade
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.PageLine
import com.otusfoss.mail.feature.read.presentation.PageScroll
import kotlin.math.roundToInt

/**
 * What the page at [index], scrolled to [scroll], runs under: its text fades out before the header,
 * which ends at [headerBottom], and before the bar, [bottom] tall. While [pinned], the words for the
 * page's files and messages stay under the header, so they are one tap away in the middle of a long mail.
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
    val pin by animateFloatAsState(if (pinned) 1f else 0f, motionTween(), label = "Pinned words")
    var rowHeight by remember { mutableIntStateOf(0) }
    EdgeFade(
        Modifier
            .graphicsLayer {
                // At the top nothing is under the header yet, and the item rests where the fade would be.
                val above = scroll.point.aboveText ?: Float.POSITIVE_INFINITY
                alpha = (above / PageTokens.edgeFade.toPx()).coerceIn(0f, 1f)
            }.layout { measurable, constraints ->
                val height = (headerBottom.floatValue + rowHeight * pin + PageTokens.edgeFade.toPx()).roundToInt()
                val fade = measurable.measure(Constraints.fixed(constraints.maxWidth, height))
                layout(fade.width, fade.height) { fade.place(0, 0) }
            },
    )
    BarFade(bottom)
    if (pin == 0f) return
    PinnedWords(
        lines,
        index,
        modifier
            .graphicsLayer { alpha = pin }
            .layout { measurable, constraints ->
                val row = measurable.measure(constraints)
                layout(row.width, row.height) { row.place(IntOffset(0, headerBottom.floatValue.roundToInt())) }
            }.scrollable(scroll.target, Orientation.Vertical, reverseDirection = true),
        Modifier.onSizeChanged { rowHeight = it.height },
    )
}

/** The words for the files and the messages, whose list of files opens over the text and closes with them. */
@Composable
private fun PinnedWords(
    lines: PageLines,
    index: Int,
    modifier: Modifier,
    rowModifier: Modifier,
) {
    val page = lines.state.pages.getOrNull(index) ?: return
    val body = lines.state.bodies.body(page)
    val files = pageFiles(lines, page, (body as? PageBody.Loaded)?.content)
    val grow = rememberGrow(lines.state, gap = Spacing.s)
    DisposableEffect(page.id) { onDispose { lines.state.openLines.close(page.id, PageLine.PinnedFiles) } }
    Column(modifier) {
        MailWords(
            listOfNotNull(
                files?.let { filesWord(lines, page, it, PageLine.PinnedFiles) },
                messagesWord(lines, index, grow, LocalDateFormatter.current),
            ),
            rowModifier.then(grow.modifier),
        )
        FilesCard(lines, page, files, PageLine.PinnedFiles, cardSides)
    }
}
