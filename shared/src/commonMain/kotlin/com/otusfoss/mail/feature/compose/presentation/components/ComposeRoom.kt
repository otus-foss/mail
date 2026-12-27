package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.core.designsystem.shared.panels.components.GROWN_EXPANDED_STOP
import com.otusfoss.core.designsystem.shared.panels.components.PanelExpansion
import com.otusfoss.core.designsystem.shared.panels.components.PanelScrim
import com.otusfoss.core.designsystem.shared.panels.components.grownStopHeight
import com.otusfoss.core.designsystem.shared.panels.components.quickViewHeight
import com.otusfoss.core.designsystem.shared.panels.components.rememberPanelExpansion
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.motion.LocalMotionScale
import com.otusfoss.core.designsystem.theme.motion.Motion
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The compose page's panel as it grows over the mail: its [expansion], how far the page under it is
 * [scroll]ed, and the heights that say how far the panel can grow.
 */
@Stable
internal class ComposeRoom(
    val expansion: PanelExpansion,
    val scroll: ScrollState,
    val heights: ComposeRoomHeights,
    private val scope: CoroutineScope,
    private val motionScale: Float,
) {
    /** How far down the page its files start, in pixels. */
    var filesTop = 0

    /** Whether the page asks for a link's address. */
    var linking by mutableStateOf(false)

    fun toggle() = if (expansion.expanded) expansion.collapse() else expansion.expandTo(GROWN_EXPANDED_STOP)

    /** Brings the panel back and scrolls to the files under the text. */
    fun showFiles() {
        expansion.collapse()
        scope.launch { scroll.animateScrollTo(filesTop, Motion.tween(scale = motionScale)) }
    }
}

/** How tall the panel's [rows] are, null until they are measured, and the [most] room the page leaves them. */
@Stable
internal class ComposeRoomHeights {
    var rows by mutableStateOf<Dp?>(null)
    var most by mutableStateOf(Dp.Infinity)

    val stop: Dp get() = (rows?.let(::grownStopHeight) ?: quickViewHeight()).coerceAtMost(most)
}

/** The compose page's [ComposeRoom]. Back brings a grown panel back before it leaves the page. */
@Composable
internal fun rememberComposeRoom(): ComposeRoom {
    val heights = remember { ComposeRoomHeights() }
    val expansion = rememberPanelExpansion(listOf(heights.stop))
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = expansion.expanded,
        onBackCompleted = expansion::collapse,
    )
    val motionScale = LocalMotionScale.current
    return remember(expansion, scroll, motionScale) { ComposeRoom(expansion, scroll, heights, scope, motionScale) }
}

/**
 * The [page] with its [panel] over it. The page starts below the panel's usual height and holds still
 * under a dim while the panel grows, at most to a gap above the [bottom] that the action bar takes.
 */
@Composable
internal fun PanelOverPage(
    room: ComposeRoom,
    bottom: Dp,
    panel: @Composable () -> Unit,
    page: @Composable () -> Unit,
) {
    val usual = remember { IntArray(1) }
    Layout(
        listOf(page, { PanelScrim(room.expansion) }, panel),
        Modifier.fillMaxSize(),
    ) { (pages, dims, panels), constraints ->
        val top = panels.single().measure(constraints.copy(minHeight = 0))
        if (!room.expansion.expanded) usual[0] = top.height
        val left = (constraints.maxHeight - usual[0]).coerceAtLeast(0)
        room.heights.most = (left.toDp() - bottom - PageTokens.pageInset).coerceAtLeast(PageTokens.pageInset)
        val under = pages.single().measure(Constraints.fixed(constraints.maxWidth, left))
        val dim = dims.singleOrNull()?.measure(Constraints.fixed(constraints.maxWidth, constraints.maxHeight))
        layout(constraints.maxWidth, constraints.maxHeight) {
            under.place(0, usual[0])
            dim?.place(0, 0)
            top.place(0, 0)
        }
    }
}

/**
 * Dims what floats over the page, such as a line above the bar, as far as the page dims under a grown
 * panel. Only what it draws gets darker, and the mail behind it stays covered.
 */
internal fun Modifier.dimmedWith(expansion: PanelExpansion): Modifier =
    graphicsLayer {
        compositingStrategy = if (expansion.expanded) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }.drawWithContent {
        drawContent()
        val strength = expansion.position.coerceIn(0f, 1f)
        if (strength > 0f) {
            drawRect(OtusColors.scrim, alpha = SheetTokens.SCRIM_ALPHA * strength, blendMode = BlendMode.SrcAtop)
        }
    }
