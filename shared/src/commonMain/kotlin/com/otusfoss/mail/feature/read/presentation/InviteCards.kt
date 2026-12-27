package com.otusfoss.mail.feature.read.presentation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.domain.InviteKind
import com.otusfoss.mail.feature.read.domain.Invites
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The invites of an open conversation's pages, by message id, once found. [stored] hears of each
 * one that was put in a calendar or taken out, as it then is.
 */
@Stable
internal class InviteCards(
    private val invites: Invites?,
    private val effects: ReadEffects,
    private val stored: (MailMessage, Invite) -> Unit = { _, _ -> },
) {
    private val cards = mutableStateMapOf<String, InviteCardState>()

    /** The messages whose invite file gave no invite, so far. */
    private val without = mutableStateMapOf<String, Unit>()

    /** How many changes of the date sheet each card has seen. */
    private val looked = mutableMapOf<String, Int>()

    fun of(messageId: String): InviteCardState? = cards[messageId]

    /** Whether the invite file of [messageId] is still to be looked at. */
    fun awaits(messageId: String): Boolean = invites != null && messageId !in cards && messageId !in without

    /** Whether [messageId]'s invite cannot show as one, so its file has to. */
    fun missing(messageId: String): Boolean = messageId !in cards && !awaits(messageId)

    /**
     * Looks for the invite in [source] once; it stays while the view is open. It looks again after
     * the date sheet changed the calendar, which [changes] counts, and the next time again when
     * that look failed. An answer that waits for its Undo keeps the card it was given on.
     */
    suspend fun load(
        source: InviteFile,
        changes: Int = 0,
    ) {
        val id = source.message.id
        val held = effects.answers.of(id)
        if (held != null) cards[id] = held
        val card = cards[id]
        if (invites == null || (card != null && (looked[id] ?: 0) == changes)) return
        val found = invites.find(source)
        if (found == null) {
            if (card == null) without[id] = Unit
            return
        }
        if (card == null) cards[id] = InviteCardState(source, found, invites, effects, stored) else card.refresh(found)
        looked[id] = changes
    }
}

/**
 * One invite on screen. A change shows at once and is saved behind it, one at a time, where only
 * the newest of several quick ones is sent. When it is refused the card goes back to what the
 * server has. An answer first waits in [HeldAnswers], as the organizer hears of it and that cannot
 * be taken back. Saving runs in the process's scope, so it still goes out after the view closes.
 */
@Stable
internal class InviteCardState(
    private val source: InviteFile,
    found: Invite,
    private val invites: Invites,
    private val effects: ReadEffects,
    private val stored: (MailMessage, Invite) -> Unit,
) {
    /** The invite with the changes that were saved or are on their way. */
    private var sent by mutableStateOf(found)

    /** The answer that shows but can still be taken back. */
    private var held by mutableStateOf<InviteAnswer?>(null)

    val invite: Invite get() = held?.let(sent::withAnswer) ?: sent

    /** The answer that could not be sent, until it is tried again or another is given. */
    var unsent by mutableStateOf<InviteAnswer?>(null)
        private set

    /** Whether the user answered the invitation, and nothing kept the answer from going out. */
    val answered: Boolean get() = invite.kind == InviteKind.Invitation && invite.answer != null && unsent == null

    /** Whether the calendar picker is open. */
    var picking by mutableStateOf(false)

    private var saved = found
    private var newest = 0
    private val saving = Mutex()

    /** Takes what the server holds now, unless a change of this card is still on its way. */
    fun refresh(found: Invite) {
        if (saving.isLocked) return
        saved = found
        sent = found
    }

    /** Shows [answer] and offers to take it back; [send] follows once that is no longer possible. */
    fun answer(answer: InviteAnswer) {
        if (answer == invite.answer) return
        unsent = null
        held = answer
        effects.answers.hold(source.message.id, this, answer)
    }

    fun takeBack() {
        held = null
    }

    fun send(answer: InviteAnswer) {
        unsent = null
        held = null
        val shown = sent.withAnswer(answer)
        // An answer given meanwhile takes the place of this one, so only that one can still fail.
        change(shown, { if (held == null) unsent = answer }) { invites.save(source, shown.calendar.id, answer) }
    }

    fun retry() {
        unsent?.let(::send)
    }

    fun add() {
        val shown = sent.copy(stored = true)
        change(shown, { failed("Couldn't add it. Try again.") }) {
            invites.save(source, shown.calendar.id, answer = null)
        }
    }

    fun remove() {
        val shown = sent.copy(stored = false)
        change(shown, { failed("Couldn't remove it. Try again.") }) { invites.remove(source) }
    }

    /** Moves an event that is in a calendar; one that is not only goes to [calendar] once it is saved. */
    fun pick(calendar: CalendarChoice) {
        if (calendar == invite.calendar) return
        val shown = sent.copy(calendar = calendar)
        if (!shown.stored) {
            sent = shown
            saved = saved.copy(calendar = calendar)
            return
        }
        // Moving adds and takes out nothing.
        change(shown, { failed("Couldn't move it. Try again.") }, done = {}) { invites.move(source, calendar.id) }
    }

    private fun change(
        shown: Invite,
        onFailed: () -> Unit,
        done: () -> Unit = { stored(source.message, shown) },
        save: suspend () -> Boolean,
    ) {
        sent = shown
        val turn = ++newest
        effects.launch {
            saving.withLock {
                if (turn != newest) return@withLock
                if (save()) {
                    saved = shown
                    done()
                } else if (turn == newest) {
                    sent = saved
                    onFailed()
                }
            }
        }
    }

    private fun failed(text: String) = effects.toasts.show(ToastMessage(text))
}

private fun Invite.withAnswer(answer: InviteAnswer): Invite = copy(answer = answer, stored = true, movedFrom = null)
