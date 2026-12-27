package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.core.messages.presentation.components.mailZone
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/**
 * The sheets Write opens one at a time: when the draft goes, when a missing reply brings it back,
 * and the templates.
 */
internal enum class ComposeSheet { SendLater, ReplyWait, Templates }

/** Shows [sheet], if any, over Write. */
@Composable
internal fun OpenSheet(
    sheet: ComposeSheet?,
    state: ComposeState,
    templates: TemplatesState,
    onDismiss: () -> Unit,
) {
    when (sheet) {
        ComposeSheet.SendLater -> SendLaterPrompt(state.maxDelaySeconds, state.sendAt, { state.sendAt = it }, onDismiss)
        ComposeSheet.ReplyWait -> ReplyWaitSheet(state.reminder, onDismiss)
        ComposeSheet.Templates -> TemplatesSheet(templates, state.body, onDismiss)
        null -> Unit
    }
}

/**
 * The Send later sheet from now until [maxDelaySeconds] ahead, in the device's time zone. Choosing
 * sets the time Send uses, [chosen] until then, or none for Send now.
 */
@Composable
private fun SendLaterPrompt(
    maxDelaySeconds: Long,
    chosen: LocalDateTime?,
    onChoose: (LocalDateTime?) -> Unit,
    onDismiss: () -> Unit,
) {
    // The app's clock, so that a sheet left open over midnight offers the new day's times.
    val clock = LocalMailClock.current
    val now = clock?.now ?: remember { Clock.System.now() }
    val zone = mailZone()
    SendLaterSheet(
        now.toLocalDateTime(zone),
        (now + maxDelaySeconds.seconds).toLocalDateTime(zone),
        chosen,
        onChoose,
        onDismiss,
    )
}
