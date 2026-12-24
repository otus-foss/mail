package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntSize
import com.otusfoss.core.designsystem.theme.motion.MotionCurve
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.mail.core.messages.domain.MailMessage

/**
 * The one thing [page] is opened for, on its card. Where one kind of [fact] takes the place of another,
 * the two cross-fade while the card's room follows.
 */
@Composable
internal fun PageItem(
    lines: PageLines,
    page: MailMessage,
    fact: PageFact,
) {
    val appear = fadeIn(motionTween(curve = MotionCurve.Enter))
    val leave = fadeOut(motionTween(curve = MotionCurve.Exit))
    val resize = motionTween<IntSize>()
    AnimatedContent(
        fact,
        transitionSpec = {
            // An item changes its own size, as it does on its own.
            val same = initialState.kind == targetState.kind
            appear togetherWith leave using SizeTransform { _, _ -> if (same) snap() else resize }
        },
        contentAlignment = Alignment.TopCenter,
        label = "Item",
        contentKey = { it.kind },
    ) { shown ->
        when (shown) {
            is PageFact.NotDelivered -> NotDeliveredItem(lines, page, shown.failed)
            is PageFact.Code -> CodeItem(lines, page, shown)
            is PageFact.Invite -> PageInviteItem(lines, shown.card)
            is PageFact.Parcel -> ParcelItem(lines, page, shown)
            is PageFact.NoReply -> NoReplyItem(shown.sent, lines.source.today)
            is PageFact.Date -> DateItem(lines, shown)
        }
    }
}

/** What the card shows one of at a time: the kind of fact, and for a date the date itself. */
private val PageFact.kind: Any get() = if (this is PageFact.Date) dated else this::class
