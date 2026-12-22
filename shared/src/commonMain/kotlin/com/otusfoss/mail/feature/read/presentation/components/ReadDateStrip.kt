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
import com.otusfoss.mail.core.dates.presentation.key
import com.otusfoss.mail.feature.read.presentation.ReadSheet
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.LocalDate

/**
 * The date's place: its strip, or [otherwise] while there is none. A strip looks up whether its date
 * is in the calendar while it shows, and says what [dateFace] decides from [state], [actions], and
 * the conversation's [reminder]. As a date comes or goes, the two cross-fade while the room opens or
 * closes.
 */
@Composable
internal fun ReadDateSlot(
    date: Transition<ShownDate?>,
    state: ReadState,
    actions: ReadStripActions,
    reminder: DateReminder,
    otherwise: @Composable () -> Unit,
) {
    val format = LocalDateFormatter.current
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
                    state.dateFace(actions, dated, shown.today, reminder, format),
                    onOpen = { state.sheet = ReadSheet.Date(dated) },
                )
            }
        }
    }
}

/** A [date]'s strip as of [today], with the second line and button of its [face]. A tap calls [onOpen]. */
@Composable
internal fun ReadDateStrip(
    date: MailDate,
    today: LocalDate,
    face: DateFace,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    InfoStrip(
        Res.drawable.symbol_event,
        LocalDateFormatter.current.dateTitle(date, today),
        face.detail,
        action = face.step,
        modifier = modifier,
        open = UiAction("Show the date", onClick = onOpen),
    )
}
