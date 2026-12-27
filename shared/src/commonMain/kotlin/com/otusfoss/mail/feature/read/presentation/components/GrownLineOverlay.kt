package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.util.lerp
import com.otusfoss.core.designsystem.mail.read.components.InviteCard
import com.otusfoss.core.designsystem.mail.read.components.ThreadCard
import com.otusfoss.core.designsystem.shared.actionbar.components.barReach
import com.otusfoss.core.designsystem.shared.overlays.elements.Scrim
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.content.ReadTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.feature.read.presentation.GrownReadLine
import com.otusfoss.mail.feature.read.presentation.InviteDates
import kotlin.math.roundToInt

/**
 * The card grown over the page at [index], which dims behind it with the action bar. It grows down from
 * the item or the row of words it opened from, to no further than the bar's [padding]. Its heading, a
 * tap outside, and choosing a message fold it. Answering an invite leaves it open, so the user sees the
 * event land in the day.
 */
@Composable
internal fun GrownLineOverlay(
    lines: PageLines,
    index: Int,
    padding: PaddingValues,
) {
    val state = lines.state
    val grown = state.grown
    var last by remember { mutableStateOf(grown) }
    if (grown != null && grown != last) last = grown
    val progress by animateFloatAsState(if (grown == null) 0f else 1f, motionTween(), label = "Grown line")
    val shown = last ?: return
    if (grown == null && progress == 0f) return
    val fold = { state.grown = null }
    // The backdrop folds as the card's heading does, so it says the same.
    val foldLabel =
        when (shown.kind) {
            GrownReadLine.Kind.History -> "Hide the messages"
            GrownReadLine.Kind.Invite -> "Hide the event"
        }
    Scrim(foldLabel, progress, fold)
    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(bottom = padding.barReach())
            .padding(horizontal = ReadTokens.itemMargin, vertical = PageTokens.pageInset),
    ) {
        val place = Modifier.growingFrom(shown.top) { progress }
        when (shown.kind) {
            GrownReadLine.Kind.History -> GrownHistory(lines, index, { progress }, fold, place)
            GrownReadLine.Kind.Invite -> GrownInvite(lines, index, { progress }, fold, place)
        }
    }
}

@Composable
private fun GrownHistory(
    lines: PageLines,
    index: Int,
    progress: () -> Float,
    fold: () -> Unit,
    modifier: Modifier,
) {
    val source = lines.source
    val dates = LocalDateFormatter.current
    ThreadCard(
        messagesTitle(lines.state.messageCount(source.row)),
        lines.state.pages.map { threadEntry(it, source.own, source.today, dates) },
        index,
        progress,
        onSelect = {
            lines.turnTo(it)
            fold()
        },
        onFold = fold,
        modifier,
    )
}

@Composable
private fun GrownInvite(
    lines: PageLines,
    index: Int,
    progress: () -> Float,
    fold: () -> Unit,
    modifier: Modifier,
) {
    val card = lines.act.invites.of(lines.state.pages[index].id) ?: return
    val dates = InviteDates(LocalDateFormatter.current, lines.source.today)
    InviteCard(card.content(dates), card.invite.dayView(dates), progress, fold, modifier)
}

/**
 * Puts the content's top at [top] in the window, and gives it the room under that. What it grows from
 * may be partly scrolled away, or low on a short screen, so it moves to where it has room as it grows.
 */
private fun Modifier.growingFrom(
    top: Float,
    progress: () -> Float,
): Modifier =
    layout { measurable, constraints ->
        // The box starts below the status bar, so the card's place in it depends on where it is put.
        layout(constraints.maxWidth, constraints.maxHeight) {
            val start = top - (coordinates?.positionInRoot()?.y ?: 0f)
            val lowest = (constraints.maxHeight - ReadTokens.grownRoom.toPx()).coerceAtLeast(0f)
            val rest = start.coerceIn(0f, lowest)
            val y = lerp(start, rest, progress()).roundToInt()
            val room = constraints.maxHeight - rest.roundToInt()
            measurable.measure(constraints.copy(minHeight = 0, maxHeight = room)).place(0, y)
        }
    }
