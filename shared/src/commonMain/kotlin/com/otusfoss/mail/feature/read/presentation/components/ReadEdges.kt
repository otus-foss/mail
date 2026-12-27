package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.otusfoss.core.designsystem.shared.actionbar.elements.BarFade
import com.otusfoss.core.designsystem.shared.pages.elements.EdgeFade
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import kotlin.math.roundToInt

/**
 * What the page on screen runs under as [chrome] scrolls it: its text fades out before the header, and
 * before the card above the bar, or the bar itself, [bottom] tall.
 */
@Composable
internal fun BoxScope.ReadEdges(
    chrome: ReadChrome,
    bottom: Dp,
) {
    EdgeFade(
        Modifier
            .graphicsLayer {
                // At the top nothing is under the header yet, and the text rests where the fade would be.
                val above = chrome.scroll.point.aboveText ?: Float.POSITIVE_INFINITY
                alpha = (above / PageTokens.edgeFade.toPx()).coerceIn(0f, 1f)
            }.layout { measurable, constraints ->
                val height = (chrome.header.bottom.floatValue + PageTokens.edgeFade.toPx()).roundToInt()
                val fade = measurable.measure(Constraints.fixed(constraints.maxWidth, height))
                layout(fade.width, fade.height) { fade.place(0, 0) }
            },
    )
    BarFade(bottom, chrome::lift)
}
