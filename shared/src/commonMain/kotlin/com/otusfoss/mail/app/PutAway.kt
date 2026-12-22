package com.otusfoss.mail.app

import com.otusfoss.mail.core.dates.presentation.DateEdits
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.isDated
import com.otusfoss.mail.core.messages.presentation.MailEdits
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.core.messages.presentation.ReadLaterChange
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.settings.domain.InboxContents
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.mailScope
import kotlinx.coroutines.launch

/**
 * Ends what keeps a row on the Inbox's own list besides its folder: a reminder that brought it
 * back, and a ticket that holds it on top. Filing it out of the [inbox] puts its ticket away
 * through the [edits]. A row outside what the Inbox holds has nothing to move, so Archive ends
 * both here, with one toast and one Undo, and the mail stays in its folder. One per [MailStates].
 */
internal class PutAway(
    private val services: MailServices,
    private val reminders: ReminderStates,
    edits: MailEdits,
    private val inbox: () -> InboxContents,
) {
    private val tickets = DateEdits(services.dates.kept) { services.clock.today }

    init {
        edits.observe(tickets)
    }

    /** What Archive does to [message] in [feed] instead of moving it; null when it moves as usual. */
    fun archive(
        feed: InboxFeedState,
        message: MailMessage,
    ): (() -> Unit)? {
        val inInboxList = feed.showsOwnMail && feed.mailScope == inbox().mailScope()
        val outside = inInboxList && !inbox().holds(message.location)
        val returned = if (outside) reminders.returned(message) else emptyList()
        val ticket = outside && message.isDated
        if (returned.isEmpty() && !ticket) return null
        return { end(message.takeIf { ticket }, returned) }
    }

    /** [change], which also puts a ticket away when it files the mail but keeps it where it is. */
    fun readLater(
        message: MailMessage,
        change: ReadLaterChange,
    ): ReadLaterChange {
        if (!message.isDated || !change.saves || change.leaves) return change
        return ReadLaterChange(saves = true, leaves = false) { tickets.filing(message, change.apply) }
    }

    private fun end(
        ticket: MailMessage?,
        returned: List<Reminder>,
    ) {
        val restore = ticket?.let(tickets::putAway)
        val kept = services.reminders.kept
        services.work.launch { returned.forEach { kept.drop(it.mail) } }
        services.moveToasts.moved(PUT_AWAY) {
            restore?.invoke()
            returned.forEach { kept.set(it) }
        }
    }

    private companion object {
        /** Mail put away counts and reads like archived mail in the Undo toast. */
        val PUT_AWAY =
            MoveTarget("put-away", listOf(MailboxRole.Archive.title), shortcut = MailboxRole.Archive)
    }
}

private fun InboxContents.holds(location: MailLocation): Boolean =
    location.mailboxRole?.let { it in roles } ?: ownFolders
