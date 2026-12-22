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
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.dates.presentation.components.DateSheet
import com.otusfoss.mail.core.dates.presentation.dateTitle
import com.otusfoss.mail.core.dates.presentation.daysAway
import com.otusfoss.mail.core.dates.presentation.removeWithUndo
import com.otusfoss.mail.core.dates.presentation.stillHas
import com.otusfoss.mail.feature.read.presentation.ReadContext
import kotlinx.datetime.LocalDate

/**
 * The date's place: its strip, or [otherwise] while there is none. As a date comes or goes, the two
 * cross-fade while the room opens or closes.
 */
@Composable
internal fun ReadDateSlot(
    date: Transition<ShownDate?>,
    onOpen: (DatedMail) -> Unit,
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
                ReadDateStrip(shown.dated.date, shown.today, onOpen = { onOpen(shown.dated) })
            }
        }
    }
}

/** A [date]'s strip: what it is and how far away it is from [today]. A tap calls [onOpen]. */
@Composable
internal fun ReadDateStrip(
    date: MailDate,
    today: LocalDate,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    InfoStrip(
        Res.drawable.symbol_event,
        LocalDateFormatter.current.dateTitle(date, today),
        daysAway(date.day, today),
        action = null,
        modifier = modifier,
        open = UiAction("Show the date", onClick = onOpen),
    )
}

/**
 * The sheet of the date it was opened for. Once that day is over, or the mail has that date no more,
 * it closes and changes nothing.
 */
@Composable
internal fun ReadDateSheet(
    dated: DatedMail,
    read: ReadContext,
    onDismiss: () -> Unit,
) {
    val dates = read.services.dates
    val today = read.display.today()
    if (dates.stillHas(dated, today)) {
        DateSheet(
            dated.date,
            today,
            onChange = { dates.change(dated.mail, dated.date, it) },
            onRemove = { dates.removeWithUndo(dated.mail, read.effects.toasts) },
            onDismiss = onDismiss,
        )
    } else {
        LaunchedEffect(dated) { onDismiss() }
    }
}
