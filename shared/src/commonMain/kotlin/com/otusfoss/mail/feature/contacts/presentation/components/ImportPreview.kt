package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_expand_less
import com.otusfoss.core.designsystem.resources.symbol_expand_more
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes
import com.otusfoss.core.jscontact.Card
import com.otusfoss.mail.feature.contacts.domain.ImportMode
import com.otusfoss.mail.feature.contacts.domain.ImportPlan
import com.otusfoss.mail.feature.contacts.domain.emailAddresses
import kotlin.math.roundToInt

/**
 * Every card by name over its addresses, folded away by [fold] until the heading is tapped. A card
 * whose person is already in the book carries [mode] as its label.
 */
internal fun LazyListScope.importPreview(
    cards: List<Card>,
    plan: ImportPlan?,
    mode: ImportMode,
    fold: PreviewFold,
    onToggle: () -> Unit,
) {
    if (cards.isEmpty()) return
    item {
        SettingRow(
            if (fold.expanded) "Hide preview" else "Show preview",
            onClick = onToggle,
            Modifier.sheetRowInset(),
            icon = if (fold.expanded) Res.drawable.symbol_expand_less else Res.drawable.symbol_expand_more,
        )
    }
    items(fold.rows) { index ->
        val card = cards[index]
        val label = mode.label.takeIf { plan?.match(card) != null }
        val addresses = plan?.emailAddresses(card, mode) ?: card.emailAddresses
        PreviewRow(card, addresses, label, Modifier.sheetRowInset().foldedRow(fold, index))
    }
}

/** The fold of a preview of [cards] cards, which opens and closes as Core's `Collapsible` does. */
@Composable
internal fun rememberPreviewFold(
    expanded: Boolean,
    cards: Int,
): PreviewFold {
    val transition = updateTransition(expanded, label = "Import preview")
    val shown = transition.animateFloat({ motionTween() }, label = "Shown") { if (it) 1f else 0f }
    val minRowHeight = with(LocalDensity.current) { Sizes.touchTarget.roundToPx() }
    val fitting = LocalWindowInfo.current.containerSize.height / minRowHeight + 1
    return remember(transition, cards, fitting) { PreviewFold(transition, shown, cards, minOf(cards, fitting)) }
}

/**
 * How much of a preview of [cards] rows shows. `Collapsible` would compose every row to animate their
 * height. Here only the first [fitting] rows, which fill any sheet, take part in the animation, and
 * the height of the others is taken from them.
 */
@Stable
internal class PreviewFold(
    private val transition: Transition<Boolean>,
    shown: State<Float>,
    private val cards: Int,
    fitting: Int,
) {
    val shown: Float by shown
    val expanded: Boolean get() = transition.targetState

    // The full height of each animated row in px, 0 until it is measured.
    private val heights = IntArray(fitting)

    /** How far down from its top the preview shows, in px. */
    private val revealed: Int
        get() {
            val measured = heights.filter { it > 0 }
            return if (measured.isEmpty()) 0 else (shown * measured.average() * cards).roundToInt()
        }

    /**
     * The rows in the list. A folded row has no height, so a list of them all would compose them all
     * to fill the sheet. Opening starts with every animated row, to know their height. Closing a
     * longer preview drops each row once it has folded away, so no further rows are composed.
     */
    val rows: Int by derivedStateOf {
        when {
            transition.currentState == expanded -> if (expanded) cards else 0
            expanded || cards == fitting -> fitting
            else -> heights.indices.count { top(it) < revealed }
        }
    }

    fun animates(index: Int): Boolean = index < heights.size

    /** The part of row [index], [height] px tall, that the fold has reached. */
    fun visibleHeight(
        index: Int,
        height: Int,
    ): Int {
        heights[index] = height
        return if (shown >= 1f) height else (revealed - top(index)).coerceIn(0, height)
    }

    private fun top(index: Int): Int = heights.take(index).sum()
}

/** Row [index] of a preview, faded and cut off where [fold] has not reached it yet. */
private fun Modifier.foldedRow(
    fold: PreviewFold,
    index: Int,
): Modifier {
    if (!fold.animates(index)) return this
    return graphicsLayer {
        alpha = fold.shown
        clip = fold.shown < 1f
    }.layout { measurable, constraints ->
        val row = measurable.measure(constraints)
        layout(row.width, fold.visibleHeight(index, row.height)) { row.place(0, 0) }
    }
}

/** A card's name over its [addresses], one a line; without a name the first address is the title. */
@Composable
private fun PreviewRow(
    card: Card,
    addresses: List<String>,
    label: String?,
    modifier: Modifier,
) {
    val name = card.name?.full ?: addresses.firstOrNull() ?: "No name"
    val others = addresses.filterNot { it == name }.joinToString("\n")
    SettingRow(name, onClick = null, modifier, description = others.ifEmpty { null }) {
        if (label != null) ValueButton(label)
    }
}
