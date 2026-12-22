package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntSize
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.InfoStrip
import com.otusfoss.core.designsystem.theme.motion.MotionCurve
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.presentation.dateTitle
import com.otusfoss.mail.core.dates.presentation.daysAway
import com.otusfoss.mail.core.dates.presentation.key
import com.otusfoss.mail.feature.read.presentation.ReadSheet
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.LocalDate

/**
 * The date's place: its strip, or [otherwise] while there is none. A strip says whether its date is
 * in the calendar, which it looks up while it shows, and has the one button [state] and [actions]
 * offer for it. As a date comes or goes, the two cross-fade while the room opens or closes.
 */
@Composable
internal fun ReadDateSlot(
    date: Transition<ShownDate?>,
    state: ReadState,
    actions: ReadStripActions,
    otherwise: @Composable () -> Unit,
) {
    val appear = fadeIn(motionTween(curve = MotionCurve.Enter))
    val leave = fadeOut(motionTween(curve = MotionCurve.Exit))
    val resize = motionTween<IntSize>()
    date.AnimatedContent(
        Modifier.fillMaxWidth(),
        transitionSpec = {
            // What shows without a date changes its own size at once, as it does outside this slot.
            val same = initialState?.dated == targetState?.dated
            appear togetherWith leave using SizeTransform { _, _ -> if (same) snap() else resize }
        },
        contentAlignment = Alignment.TopCenter,
        contentKey = { it?.dated },
    ) { shown ->
        Box(Modifier.fillMaxWidth()) {
            if (shown == null) {
                otherwise()
            } else {
                val dated = shown.dated
                val events = actions.services.events
                LaunchedEffect(dated.key()) { events.watch(dated) }
                LoadTicketMail(state, actions, dated, shown.today)
                ReadDateStrip(
                    dated.date,
                    shown.today,
                    saved = events.isSaved(dated),
                    step = state.dateStep(actions, dated, shown.today),
                    onOpen = { state.sheet = ReadSheet.Date(dated) },
                )
            }
        }
    }
}

/**
 * A [date]'s strip: what it is, and how far away it is from [today] or that it is [saved] in the
 * calendar, with the one [step] it offers. A tap calls [onOpen].
 */
@Composable
internal fun ReadDateStrip(
    date: MailDate,
    today: LocalDate,
    saved: Boolean,
    step: UiAction?,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    InfoStrip(
        Res.drawable.symbol_event,
        LocalDateFormatter.current.dateTitle(date, today),
        if (saved) "In your calendar" else daysAway(date.day, today),
        action = step,
        modifier = modifier,
        open = UiAction("Show the date", onClick = onOpen),
    )
}
