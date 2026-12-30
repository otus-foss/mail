package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otusfoss.mail.feature.read.presentation.GrownReadLine
import com.otusfoss.mail.feature.read.presentation.ReadState

/** Grows a card over the page from where an item or a row of words is: put [modifier] on it and [open] a kind. */
internal class LineGrow(
    val modifier: Modifier,
    val open: (GrownReadLine.Kind) -> Unit,
)

/** The card's top starts [gap] below the top of what it grows from. */
@Composable
internal fun rememberGrow(
    state: ReadState,
    gap: Dp = 0.dp,
): LineGrow {
    var top by remember { mutableFloatStateOf(0f) }
    val start = with(LocalDensity.current) { gap.toPx() }
    return LineGrow(Modifier.onGloballyPositioned { top = it.positionInRoot().y }) { kind ->
        state.grown = GrownReadLine(kind, top + start)
    }
}
