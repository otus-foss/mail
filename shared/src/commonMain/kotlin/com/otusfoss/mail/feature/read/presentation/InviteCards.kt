package com.otusfoss.mail.feature.read.presentation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.core.dates.domain.CalendarDate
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
 * one that was put in a calendar or taken out, as it then is. [added] tells whether this device
 * added the event of a message's file.
 */
@Stable
internal class InviteCards(
    private val invites: Invites?,
    private val effects: ReadEffects,
    private val added: (MailMessage) -> Boolean = { true },
    private val stored: (MailMessage, Invite) -> Unit = { _, _ -> },
) {
    private val cards = mutableStateMapOf<String, InviteCardState>()

    /** The messages whose invite file gave no invite, so far. */
    private val without = mutableStateMapOf<String, Unit>()

    /** The bookings each card was looked up with, and how many changes of the date sheet it has seen. */
    private val looked = mutableMapOf<String, Pair<List<CalendarDate>, Int>>()

    fun of(messageId: String): InviteCardState? = cards[messageId]

    /** Whether the invite file of [messageId] is still to be looked at. */
    fun awaits(messageId: String): Boolean = invites != null && messageId !in cards && messageId !in without

    /** Whether [messageId]'s invite cannot show as one, so its file has to. */
    fun missing(messageId: String): Boolean = messageId !in cards && !awaits(messageId)

    /**
     * Looks for the invite in [source] once; it stays while the view is open. It looks again after
     * the date sheet changed the calendar, which [changes] counts, or the mail's bookings were
     * read, and the next time again when that look failed.
     */
    suspend fun load(
        source: InviteFile,
        changes: Int = 0,
    ) {
        val id = source.message.id
        val card = cards[id]
        val asked = source.bookings to changes
        if (invites == null || (card != null && looked[id] == asked)) return
        val found = invites.find(source)
        if (found == null) {
            if (card == null) without[id] = Unit
            return
        }
        if (card == null) {
            cards[id] = InviteCardState(source, found, invites, effects, { added(source.message) }, stored)
        } else {
            card.refresh(source, found)
        }
        looked[id] = asked
    }
}

/**
 * One invite on screen. A change shows at once and is saved behind it, one at a time, where only
 * the newest of several quick ones is sent. When it is refused the card goes back to what the
 * server has. Saving runs in the process's scope, so an answer still goes out after the view closes.
 */
@Stable
internal class InviteCardState(
    private var source: InviteFile,
    found: Invite,
    private val invites: Invites,
    private val effects: ReadEffects,
    private val added: () -> Boolean = { true },
    private val stored: (MailMessage, Invite) -> Unit,
) {
    var invite by mutableStateOf(found)
        private set

    /** The answer that could not be sent, until it is tried again or another is given. */
    var unsent by mutableStateOf<InviteAnswer?>(null)
        private set

    /** Whether the user answered the invitation, and the answer went out or is on its way. */
    val answered: Boolean get() = invite.kind == InviteKind.Invitation && invite.answer != null && unsent == null

    /** Whether the calendar picker is open. */
    var picking by mutableStateOf(false)

    private var addedHere by mutableStateOf(false)

    /** Whether Remove is the card's to offer for an event that was not called off. */
    val mayRemove: Boolean get() = invite.removable && (addedHere || added())

    private var saved = found

    /** The calendar the user picked that no save has put it in yet. */
    private var picked: String? = null
    private var newest = 0
    private val saving = Mutex()

    /** Takes what the server holds now, unless a change of this card is still on its way. */
    fun refresh(
        looked: InviteFile,
        found: Invite,
    ) {
        source = looked
        if (saving.isLocked) return
        picked = null
        saved = found
        invite = found
    }

    fun answer(answer: InviteAnswer) {
        if (answer == invite.answer) return
        unsent = null
        val seen = invite
        change(
            { it.copy(calendar = seen.calendar, answer = answer, stored = true, movedFrom = null) },
            { unsent = answer },
            // Offered again, unless the user gave another answer since.
            overtaken = {
                if (invite.answer == answer) {
                    invite = invite.copy(answer = saved.answer)
                    unsent = answer
                }
            },
        ) { invites.save(source, picked, answer, seen) }
    }

    fun retry() {
        unsent?.let(::answer)
    }

    fun add() {
        val seen = invite
        addedHere = true
        change({ it.copy(calendar = seen.calendar, stored = true) }, { failed("Couldn't add it. Try again.") }) {
            invites.save(source, picked, answer = null, seen)
        }
    }

    fun remove() {
        val seen = invite
        change({ it.copy(stored = false) }, { failed("Couldn't remove it. Try again.") }) {
            invites.remove(source, seen)
        }
    }

    /** Moves an event that is in a calendar; one that is not only goes to [calendar] once it is saved. */
    fun pick(calendar: CalendarChoice) {
        if (calendar == invite.calendar) return
        picked = calendar.id
        if (!invite.stored) {
            invite = invite.copy(calendar = calendar)
            saved = saved.copy(calendar = calendar)
            return
        }
        // Moving adds and takes out nothing.
        change({ it.copy(calendar = calendar) }, { failed("Couldn't move it. Try again.") }, done = {}) {
            invites.move(source, calendar.id)
        }
    }

    /**
     * Shows [edit] and saves it. What the server has then is [edit] of what it had before, so an
     * answer that did not go out is never taken as sent with a later change. [overtaken] hears when
     * this change did not go out and a newer one is under way.
     */
    private fun change(
        edit: (Invite) -> Invite,
        onFailed: () -> Unit,
        done: (Invite) -> Unit = { stored(source.message, it) },
        overtaken: () -> Unit = {},
        save: suspend () -> Boolean,
    ) {
        invite = edit(invite)
        val turn = ++newest
        effects.launch {
            saving.withLock {
                val went = turn == newest && save()
                val now = if (went || turn != newest) null else invites.changedSince(saved, source)
                when {
                    went -> keep(edit(saved), done, shows = turn == newest)
                    turn != newest -> overtaken()
                    else -> goBack(now, onFailed)
                }
            }
        }
    }

    private fun keep(
        now: Invite,
        done: (Invite) -> Unit,
        shows: Boolean,
    ) {
        saved = now
        picked = picked.takeUnless { it == now.calendar.id }
        if (shows) invite = now
        done(now)
    }

    /** Takes back a refused change. An event that changed meanwhile shows as it is [now], which says why. */
    private fun goBack(
        now: Invite?,
        onFailed: () -> Unit,
    ) {
        saved = now ?: saved
        invite = saved
        picked = picked.takeUnless { saved.stored || now != null }
        if (now == null) onFailed()
    }

    private fun failed(text: String) = effects.toasts.show(ToastMessage(text))
}

/** The invite in [source] as it is now, when the event moved or was called off since it was [seen]. */
private suspend fun Invites.changedSince(
    seen: Invite,
    source: InviteFile,
): Invite? = find(source)?.takeIf { it.time != seen.time || it.kind != seen.kind }
