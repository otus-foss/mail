package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * The answers to invitations that already show and can still be taken back. Each has a toast with
 * Undo and is sent once that toast goes, by its timer or a swipe. A newer answer to the same
 * invitation replaces the one before it and its toast. While an answer waits, [launch] runs a watch
 * that also sends it when the app is no longer [shown].
 */
class HeldAnswers(
    private val toasts: ToastState,
    private val launch: (suspend () -> Unit) -> Unit,
    private val shown: Flow<Boolean> = flowOf(true),
) {
    private val waiting = MutableStateFlow(emptyMap<String, Held>())

    /** The card of [messageId] while its answer waits, for a mail that opens again before it is sent. */
    internal fun of(messageId: String): InviteCardState? = waiting.value[messageId]?.card

    /** Says that [card], the invitation in [messageId], got [answer], and sends it unless it is taken back. */
    internal fun hold(
        messageId: String,
        card: InviteCardState,
        answer: InviteAnswer,
    ) {
        val held = Held(messageId, card, answer)
        val first = waiting.value.isEmpty()
        waiting.update { it + (messageId to held) }
        toasts.show(
            ToastMessage(
                answer.toastText,
                UiAction("Undo") { settle(held, card::takeBack) },
                group = AnswerToast(messageId),
                onClose = { send(held) },
                durationMillis = UNDO_WINDOW.inWholeMilliseconds,
            ),
        )
        if (first) launch(::sendOnceHidden)
    }

    /**
     * A toast only counts its time while it is drawn, so this sends what waits and closes the toasts
     * once the app was not [shown] for the Undo window. It ends when nothing waits any more.
     */
    private suspend fun sendOnceHidden() =
        combine(shown, waiting, ::Pair)
            .takeWhile { (_, waits) -> waits.isNotEmpty() }
            .collectLatest { (visible, waits) ->
                if (visible) return@collectLatest
                delay(UNDO_WINDOW)
                waits.values.forEach { held ->
                    send(held)
                    toasts.dismiss(AnswerToast(held.messageId))
                }
            }

    private fun send(held: Held) = settle(held) { held.card.send(held.answer) }

    /** Runs [step] once per answer: a toast can still be fading out when a newer answer has replaced its own. */
    private fun settle(
        held: Held,
        step: () -> Unit,
    ) {
        if (waiting.value[held.messageId] !== held) return
        waiting.update { it - held.messageId }
        step()
    }

    private class Held(
        val messageId: String,
        val card: InviteCardState,
        val answer: InviteAnswer,
    )

    private data class AnswerToast(
        val messageId: String,
    )
}

/** The [HeldAnswers] of the whole process, whose watch over [shown] runs in [work]. */
internal fun heldAnswers(
    toasts: ToastState,
    work: CoroutineScope,
    shown: Flow<Boolean>,
) = HeldAnswers(toasts, { task -> work.launch { task() } }, shown)

/** How long an answer can be taken back, as in Otus Calendar. */
private val UNDO_WINDOW = 6.seconds

private val InviteAnswer.toastText: String
    get() =
        when (this) {
            InviteAnswer.Accepted -> "Invitation accepted"
            InviteAnswer.Maybe -> "Marked as maybe"
            InviteAnswer.Declined -> "Invitation declined"
        }
