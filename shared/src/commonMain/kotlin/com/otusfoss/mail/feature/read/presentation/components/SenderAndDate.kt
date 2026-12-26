package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.people.SenderTokens

/**
 * The [sender]'s pill and the [date]'s beside it. A long name gives way to the date and fades, down to
 * [SenderTokens.pillMinWidth]; with less room than that, the date goes to a second line instead.
 */
@Composable
internal fun SenderAndDate(
    modifier: Modifier,
    sender: @Composable () -> Unit,
    date: @Composable () -> Unit,
) {
    Layout(contents = listOf(sender, date), modifier, SenderAndDatePolicy)
}

private object SenderAndDatePolicy : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<List<Measurable>>,
        constraints: Constraints,
    ): MeasureResult {
        val (sender, date) = measurables.map { it.single() }
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val datePill = date.measure(loose)
        val beside = datePill.width + Spacing.inlineGap.roundToPx()
        val leastPill = (SenderTokens.pillMinWidth * fontScale).roundToPx()
        val needed = minOf(sender.maxIntrinsicWidth(loose.maxHeight), leastPill)
        val fits = loose.maxWidth - beside >= needed
        val senderPill = sender.measure(if (fits) loose.copy(maxWidth = loose.maxWidth - beside) else loose)
        val height = if (fits) maxOf(senderPill.height, datePill.height) else senderPill.height + datePill.height
        return layout(constraints.maxWidth, constraints.constrainHeight(height)) {
            senderPill.placeRelative(0, 0)
            if (fits) {
                datePill.placeRelative(senderPill.width + Spacing.inlineGap.roundToPx(), 0)
            } else {
                datePill.placeRelative(0, senderPill.height)
            }
        }
    }
}
