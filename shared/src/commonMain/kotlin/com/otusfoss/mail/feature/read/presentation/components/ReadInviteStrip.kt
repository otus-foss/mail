package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.otusfoss.core.designsystem.mail.read.components.InviteCard
import com.otusfoss.core.designsystem.mail.read.components.InviteStrip
import com.otusfoss.core.designsystem.shared.overlays.elements.Scrim
import com.otusfoss.core.designsystem.shared.rows.components.UnfoldingStripCard
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.isInvite
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.presentation.InviteCardState
import com.otusfoss.mail.feature.read.presentation.InviteDates
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.LocalDate

/** The invite in one of [page]'s [files], looked up when the page first shows it; null until found. */
@Composable
internal fun pageInvite(
    page: MailMessage,
    files: List<MailAttachment>,
    actions: ReadStripActions,
): InviteCardState? {
    val file = files.firstOrNull { it.isInvite } ?: return null
    LaunchedEffect(actions.invites, page.id, file.blobId) { actions.invites.load(InviteFile(page, file)) }
    return actions.invites.of(page.id)
}

/** The folded [card], which fades in once found. A tap or a swipe up opens its day, when it has one. */
@Composable
internal fun ReadInviteStrip(
    card: InviteCardState,
    state: ReadState,
    folds: StripFolds,
    today: LocalDate,
) {
    val density = LocalDensity.current
    val drag = rememberFoldSwipe(rememberUnfoldDrag(folds.invite) { state.inviteOpen = it })
    val opens = card.invite.dayView != null
    val open = { state.inviteOpen = true }
    val shown = remember(card) { MutableTransitionState(initialState = false).apply { targetState = true } }
    AnimatedVisibility(shown, enter = fadeIn(motionTween())) {
        InviteStrip(
            card.content(InviteDates(LocalDateFormatter.current, today)),
            open.takeIf { opens },
            Modifier
                .onSizeChanged { folds.inviteHeight = with(density) { it.height.toDp() } }
                .then(if (opens) drag else Modifier),
        )
    }
}

/**
 * The [card] grown upward into its day, over the page, which dims behind it with the action bar.
 * It grows from the folded card's place above the bar's [padding], with the finger while it drags.
 * Its header, a tap outside, and dragging it down fold it. Answering leaves it open, so the user
 * sees the event land in the day.
 */
@Composable
internal fun ReadInviteOverlay(
    card: InviteCardState,
    state: ReadState,
    folds: StripFolds,
    today: LocalDate,
    padding: PaddingValues,
) {
    val day = card.invite.dayView ?: return
    val unfold = folds.invite
    val fold = { state.inviteOpen = false }
    LaunchedEffect(state.inviteOpen) { unfold.animateTo(state.inviteOpen) }
    val drag = rememberUnfoldDrag(unfold) { state.inviteOpen = it }
    val content = card.content(InviteDates(LocalDateFormatter.current, today))
    if (unfold.fraction > 0f) Scrim("Fold the day", unfold.fraction, fold)
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(padding)
            .padding(PageTokens.pageInset),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val room = maxHeight
        UnfoldingStripCard(
            unfold,
            folds.inviteHeight,
            { InviteStrip(content, onOpen = {}) },
            rememberFoldSwipe(drag),
        ) { InviteCard(content, day, fold, maxHeight = room) }
    }
}

/** Where the event of [card] goes, among the calendars the user can write to. */
@Composable
internal fun InviteCalendarSheet(card: InviteCardState) {
    if (!card.picking) return
    val invite = card.invite
    ChoiceSheet(
        "Calendar",
        ChoiceOptions(invite.calendars, invite.calendar),
        row = { ChoiceRow(it.name, swatch = it.tint) },
        onSelect = card::pick,
        onDismiss = { card.picking = false },
    )
}
